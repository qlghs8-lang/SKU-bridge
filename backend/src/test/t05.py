"""Run from backend against an isolated skubridge-t05-mysql on 3321 only."""
from urllib.parse import urlencode
import json
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError


container = sys.argv[2] if len(sys.argv) > 2 else 'skubridge-t05-mysql'
assert container.startswith('skubridge-t05') and container.endswith('-mysql')


def sql(statement):
    return subprocess.run(['docker', 'exec', '-i', container, 'sh', '-c',
        'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -BN -uskubridge skubridge'],
        input=statement, encoding='utf8', stdout=subprocess.PIPE, check=True).stdout.strip()


def request(path, payload=None, expected=200, method=None):
    data = json.dumps(payload).encode() if payload is not None else None
    req = Request('http://127.0.0.1:18321/api'+path, data,
                  {'Content-Type': 'application/json'}, method=method or ('POST' if data or path.endswith('/apply') else 'GET'))
    try:
        response = urlopen(req, timeout=10)
    except HTTPError as error:
        response = error
    with response:
        result = json.load(response)
        assert response.status in (expected if isinstance(expected, tuple) else (expected,)), result
        return result


from uuid import uuid4
from datetime import datetime


def retry(path, version, key=None, expected=200):
    return request(path+'/retry', dict(version=version, requestId=key or str(uuid4())), expected)


def edit(path, version, payload, expected=200, reason=' verified '):
    return request(path, dict(version=version, workingPayload=payload, reason=reason), expected, 'PATCH')


def logs(**filters):
    return request('/audit-logs?' + urlencode(filters))


def run():
    batch = json.loads(Path('../fixtures/import-b.json').read_text(encoding='utf8'))
    job = request('/imports/validate', batch, 201)
    url = f"/imports/{job['jobId']}"
    applied = request(url+'/apply')
    assert request('/exceptions?status=OPEN&size=1')['total'] == 2
    case = request('/exceptions?errorCode=BARCODE_CONFLICT')['items'][0]
    path = '/exceptions/'+str(case['id'])
    original = batch['items'][2]
    assert case == request(path) and case['originalPayload'] == case['workingPayload'] == original
    fixed = dict(original, barcode='000123450004')
    for invalid in (dict(fixed, storeCode='A'), dict(fixed, barcode=123), []):
        edit(path, 0, invalid, 400)
    edit(path, 0, fixed, 400, ' ')
    retry(path, 0, 'bad', 400)
    assert request(path) == case
    changed = edit(path, 0, fixed)
    assert changed == dict(case, workingPayload=fixed, version=1, latestReason='verified')
    assert edit(path, 0, original, 409)['code'] == 'VERSION_CONFLICT'
    assert retry(path, 0, expected=409)['code'] == 'VERSION_CONFLICT'
    key = str(uuid4())
    result = retry(path, 1, key)
    assert result == dict(requestId=key, action='CREATE', errorCode=None, skuId=result['skuId'],
        exceptionId=case['id'], status='RESOLVED', attemptCount=1, version=2)
    assert request('/skus/'+str(result['skuId']))['barcodes'] == [fixed['barcode']]
    assert sql('select count(*) from skus') == '4'
    resolved = request(path)
    assert resolved['resolvedAt'] and resolved['originalPayload'] == original
    assert request(url) == applied and retry(path, 1, key) == result
    assert retry(path, 2, expected=409)['code'] == 'ALREADY_RESOLVED'
    edit(path, 2, fixed, 409)
    assert request(path) == resolved
    print('PASS TC11')

    other = '/exceptions/'+str(applied['rows'][3]['exceptionId'])
    failed_key = str(uuid4())
    with ThreadPoolExecutor(2) as pool:
        failed, replay = pool.map(lambda _: retry(other, 0, failed_key), range(2))
    assert failed == replay and failed['status'] == 'OPEN' and failed['attemptCount'] == 1
    assert failed['errorCode'] == 'INVALID_FIELD' and failed['version'] == 1
    edit(other, 1, dict(batch['items'][3], sourceSkuCode='P000004'))
    assert retry(other, 2)['status'] == 'RESOLVED'
    assert retry(other, 0, failed_key) == failed
    assert retry(other, 3, expected=409)['code'] == 'ALREADY_RESOLVED'
    assert sql('select count(*) from retry_attempts') == '3'
    print('PASS TC12')

    item = dict(original, externalProductId='X', sourceSkuCode='X', barcode='009')
    preview = request('/imports/validate', dict(storeCode='B', items=[item,dict(item,name='Y')]), 201)
    rows = request(f"/imports/{preview['jobId']}/apply")['rows']
    x, y = ['/exceptions/'+str(r['exceptionId']) for r in rows]
    for version, candidate in enumerate([item, dict(item,externalProductId='Y',barcode='008'),
                                         dict(item,externalProductId='Y',sourceSkuCode='Y')]):
        edit(y, version, candidate)
        assert retry(x, version)['errorCode'] == 'OPEN_EXCEPTION_CONFLICT'
        assert request(x)['status'] == 'OPEN'
    edit(y, 3, dict(candidate,barcode='008'))
    assert retry(x, 3)['action'] == 'CREATE'
    assert request(y)['originalPayload'] == dict(item,name='Y')
    bad = dict(item, externalProductId='Z', sourceSkuCode='Z', barcode=123)
    preview = request('/imports/validate', dict(storeCode='B', items=[bad,dict(bad,barcode='bad')]), 201)
    rows = request(f"/imports/{preview['jobId']}/apply")['rows']
    z = '/exceptions/'+str(rows[1]['exceptionId'])
    edit(z, 0, dict(bad,barcode='010'))
    assert retry(z, 1)['errorCode'] == 'OPEN_EXCEPTION_CONFLICT'
    print('PASS TC13')

    entries = logs(size=100)['items']
    assert all(a['actor']=='LOCAL_OPERATOR' and a['correlationId'] for a in entries)
    assert entries == sorted(entries,key=lambda a:(datetime.fromisoformat(a['occurredAt'].replace('Z','+00:00')),a['id']),reverse=True)
    assert logs(page=1,size=2)['items'] == entries[2:4]
    edits = logs(action='EDIT_EXCEPTION',targetType='EXCEPTION')['items']
    log = next(a for a in edits if a['targetId']==case['id'])
    assert log['before']==case and log['after']==changed and log['reason']=='verified'
    for outcome in (failed,result):
        records = logs(correlationId=outcome['requestId'])['items']
        assert len(records)==1 and records[0]['after']==outcome and records[0]['action']=='RETRY_EXCEPTION'
    stamp = log['occurredAt']
    assert log in logs(size=100, **{'from':stamp})['items'] and log not in logs(size=100,to=stamp)['items']
    for query in ('size=101','page=-1','from=bad','action=BAD'):
        request('/audit-logs?'+query,expected=400)
    for method in ('PATCH','DELETE'):
        request('/audit-logs',expected=405,method=method)
        request('/audit-logs/'+str(log['id']),expected=(404,405),method=method)
    assert logs(size=100)['items']==entries
    print('PASS TC17')


if __name__ == '__main__':
    assert subprocess.check_output(['docker','port',container,'3306/tcp'],text=True).strip() == '127.0.0.1:3321'
    process = subprocess.Popen(['java','-jar',sys.argv[1],'--server.port=18321','--spring.profiles.active=demo',
        '--spring.datasource.url=jdbc:mysql://127.0.0.1:3321/skubridge?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true'])
    try:
        for _ in range(120):
            assert process.poll() is None
            try:
                request('/imports')
                if sql('select count(*) from stores') == '2':
                    break
            except URLError:
                pass
            time.sleep(.25)
        else:
            raise TimeoutError()
        run()
    finally:
        if process.poll() is None:
            process.terminate()
        process.wait()




