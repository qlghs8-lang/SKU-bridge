"""Run from backend against an isolated skubridge-t03-mysql on 3319 only."""
import hashlib
import json
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError


container = sys.argv[2] if len(sys.argv) > 2 else 'skubridge-t03-mysql'
assert container.startswith('skubridge-t03') and container.endswith('-mysql')


def sql(statement):
    return subprocess.run(['docker', 'exec', '-i', container, 'sh', '-c',
        'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -BN -uskubridge skubridge'],
        input=statement, encoding='utf8', stdout=subprocess.PIPE, check=True).stdout.strip()


def request(path, payload=None, expected=200):
    data = json.dumps(payload).encode() if payload is not None else None
    req = Request('http://127.0.0.1:18319/api/imports'+path, data,
                  {'Content-Type': 'application/json'}, method='POST' if data or path.endswith('/apply') else 'GET')
    try:
        response = urlopen(req, timeout=10)
    except HTTPError as error:
        response = error
    with response:
        result = json.load(response)
        assert response.status in (expected if isinstance(expected, tuple) else (expected,)), result
        return result


def preview(*items):
    return request('/validate', dict(storeCode='B', items=items), 201)


def apply(job, expected=200):
    return request(f"/{job['jobId']}/apply", expected=expected)


def item(key, **fields):
    return dict(dict(externalProductId=key, externalOptionId='DEFAULT',
                     sourceSkuCode=key, name=key), **fields)


def candidate(key, attempt):
    digest = hashlib.sha256(f'B|{key}|DEFAULT|{attempt}'.encode()).hexdigest()
    return 'EC-B-'+digest[:20]


def run():
    batch = json.loads(Path('../fixtures/import-b.json').read_text(encoding='utf8'))['items']
    counts = ';'.join('select count(*) from '+t for t in ['skus','source_mappings','barcode_aliases'])
    assert sql(counts).split() == ['1']*3
    p = preview(*batch)
    assert sql(counts).split() == ['1']*3
    assert [r['action'] for r in p['rows']] == ['AUTO_MAP','CREATE','REVIEW','REVIEW']
    target = 'EC-B-'+hashlib.sha256(b'B|B1|BL-L|0').hexdigest()[:20]
    assert [r['proposedTargetCode'] for r in p['rows'][:2]] == [target,'P000002']
    assert [r['errorCode'] for r in p['rows'][2:]] == ['BARCODE_CONFLICT','INVALID_FIELD']
    collision = item('hash',sourceSkuCode='P000001')
    blockers = [item('block'+str(i),sourceSkuCode=candidate('hash',i)) for i in range(10)]
    assert preview(blockers[0],collision)['rows'][1]['proposedTargetCode'] == candidate('hash',1)
    assert preview(*blockers,collision)['rows'][-1]['errorCode'] == 'TARGET_CODE_EXHAUSTED'
    print('PASS TC20')
    a = apply(p)
    assert a == apply(p) == request('/'+str(p['jobId']))
    assert a['rows'][2]['exceptionId'] and a['rows'][3]['exceptionId']
    assert sql('select source_sku_code,target_code from source_mappings order by id').split() == [
        'P000001','P000001','P000001',target,'P000002','P000002']
    assert apply(preview(*batch))['counts']['UNCHANGED'] == 2
    assert sql(counts).split() == ['3']*3
    renamed = dict(batch[0], name='new', barcode='')
    old = preview(renamed)
    row = apply(preview(renamed))['rows'][0]
    assert (row['action'],row['skuId'],row['appliedTargetCode']) == ('UPDATE_NAME',a['rows'][0]['skuId'],target)
    assert sql("select version,barcode from skus join barcode_aliases on skus.id=sku_id where name='new'").split() == ['1','000123450002']
    assert apply(old,409)['code'] == 'STALE_PREVIEW'
    assert preview(item('other',sourceSkuCode='P000002'))['rows'][0]['errorCode'] == 'SOURCE_CODE_CONFLICT'
    for change in [dict(barcode='000999'),dict(sourceSkuCode='changed'),dict(color='RED'),dict(size='XL')]:
        assert preview(dict(renamed,**change))['rows'][0]['errorCode'] == 'IDENTITY_CHANGE'
    print('PASS TC19')
    print('PASS TC01-07, omitted/new barcode, stale version')
    errors = preview({},item('bad',barcode=123),item('x'),item('x',name='y'),
        item('y'),item('z',sourceSkuCode='y'),item('f',barcode='01'),item('g',barcode='01'),
        item('ok'),item('ok',name=' ok '),batch[2],batch[2])
    assert [r['errorCode'] for r in errors['rows']] == (['INVALID_FIELD']*2+
        ['BATCH_IDENTITY_CONFLICT']*2+['SOURCE_CODE_CONFLICT']*2+['BARCODE_CONFLICT']*2+
        [None,'BATCH_DUPLICATE','BARCODE_CONFLICT','BATCH_DUPLICATE'])
    request('/validate',dict(storeCode='B',items=[{}]*101),400)
    request('/validate',dict(storeCode='X',items=[{}]),404)
    assert request('?storeCode=B&status=APPLIED&size=2')['total'] == 3
    print('PASS TC08, list and request validation')
    first, second = preview(item('same')), preview(item('different',sourceSkuCode='same'))
    apply(first)
    assert apply(second,409)['code'] == 'STALE_PREVIEW'
    assert preview(item('different',sourceSkuCode='same'))['rows'][0]['errorCode'] == 'SOURCE_CODE_CONFLICT'
    with ThreadPoolExecutor(2) as pool:
        one = preview(item('race'))
        left,right = pool.map(apply,[one,one])
        assert left == right
        pair = [preview(item('race2')),preview(item('race2'))]
        both = list(pool.map(lambda j: apply(j,(200,409)),pair))
        assert sorted(r.get('code','OK') for r in both) == ['OK','STALE_PREVIEW']
    assert sql("select count(*) from source_mappings where source_sku_code in ('race','race2')") == '2'
    print('PASS TC14-15')
    failure = preview(item('rollback',barcode='123456'),{})
    snapshot = ';'.join('select * from '+t+' order by id' for t in
        'skus source_mappings barcode_aliases audit_logs exception_cases import_jobs import_rows'.split())
    before = sql(snapshot)
    # Force a failure on the last audit insert only in this disposable test DB.
    sql("alter table audit_logs add constraint t03_fault check (action <> 'APPLY_JOB' or target_id <> %d)" % failure['jobId'])
    try:
        assert apply(failure,500)['code'] == 'INTERNAL_ERROR'
        assert before == sql(snapshot)
        assert request('/'+str(failure['jobId']))['status'] == 'PREVIEWED'
    finally:
        sql('alter table audit_logs drop check t03_fault')
    print('PASS TC16')


if __name__ == '__main__':
    assert subprocess.check_output(['docker','port',container,'3306/tcp'],text=True).strip() == '127.0.0.1:3319'
    process = subprocess.Popen(['java','-jar',sys.argv[1],'--server.port=18319','--spring.profiles.active=demo',
        '--spring.datasource.url=jdbc:mysql://127.0.0.1:3319/skubridge?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true'])
    try:
        for _ in range(120):
            assert process.poll() is None
            try:
                request('')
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
