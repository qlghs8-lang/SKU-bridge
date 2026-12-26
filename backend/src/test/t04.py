"""Run from backend against an isolated skubridge-t04-mysql on 3320 only."""
from urllib.parse import urlencode
import json
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError


container = sys.argv[2] if len(sys.argv) > 2 else 'skubridge-t04-mysql'
assert container.startswith('skubridge-t04') and container.endswith('-mysql')


def sql(statement):
    return subprocess.run(['docker', 'exec', '-i', container, 'sh', '-c',
        'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -BN -uskubridge skubridge'],
        input=statement, encoding='utf8', stdout=subprocess.PIPE, check=True).stdout.strip()


def request(path, payload=None, expected=200):
    data = json.dumps(payload).encode() if payload is not None else None
    req = Request('http://127.0.0.1:18320/api'+path, data,
                  {'Content-Type': 'application/json'}, method='POST' if data or path.endswith('/apply') else 'GET')
    try:
        response = urlopen(req, timeout=10)
    except HTTPError as error:
        response = error
    with response:
        result = json.load(response)
        assert response.status in (expected if isinstance(expected, tuple) else (expected,)), result
        return result


def search(query, expected=200, **filters):
    return request('/products/search?' + urlencode(dict(query=query, **filters)), expected=expected)


def run():
    batch = json.loads(Path('../fixtures/import-b.json').read_text(encoding='utf8'))
    job = request('/imports/validate', batch, 201)
    request(f"/imports/{job['jobId']}/apply")
    result = search(' P000001 ', type='SOURCE')
    assert result['matchStatus'] == 'AMBIGUOUS' and not result['truncated']
    a, b = result['items']
    assert [a['storeCode'], b['storeCode']] == ['A', 'B']
    assert search('P000001')['items'] == [a, b]
    filtered = search('P000001', type='SOURCE', storeCode='B')
    assert filtered['matchStatus'] == 'UNIQUE' and filtered['items'] == [b]
    for value in ('missing', 'p000001', 'P00000', '123450001', 'sku-1'):
        assert search(value)['matchStatus'] == 'NOT_FOUND'
    for kind, value in [('INTERNAL', b['internalSkuCode']), ('TARGET', b['targetCode']),
                        ('BARCODE', '000123450002')]:
        assert search(value, type=kind)['items'] == [b]
    assert search('000123450002', storeCode='A')['items'] == []
    search(' ', 400)
    search('x', 400, type='BAD')
    request('/skus/999999', expected=404)
    print('PASS TC09')

    path = '/skus/' + str(b['skuId'])
    assert request(path) == b
    payload = dict(barcode=' 000009 ', reason=' verified ')
    for bad in (123, '', '00X', '0'*33):
        request(path+'/identifiers', dict(payload, barcode=bad), 400)
    request(path+'/identifiers', dict(payload, reason=' '), 400)
    def add(_):
        return request(path+'/identifiers', payload)
    with ThreadPoolExecutor(2) as pool:
        first, repeated = pool.map(add, range(2))
    assert first == repeated == add(None) == dict(b, barcodes=['000123450002', '000009'])
    conflict = request(f"/skus/{a['skuId']}/identifiers", payload, 409)
    assert conflict['code'] == 'BARCODE_CONFLICT'
    assert request(path) == first and request(f"/skus/{a['skuId']}") == a
    assert search('000009', type='BARCODE')['items'] == [first]
    assert sql("""select target_id,actor,reason,json_length(before_json,'$.barcodes'),
        json_length(after_json,'$.barcodes') from audit_logs where action='ADD_BARCODE'""").split() == [
        str(b['skuId']), 'LOCAL_OPERATOR', 'verified', '1', '2']
    print('PASS TC10')


if __name__ == '__main__':
    assert subprocess.check_output(['docker','port',container,'3306/tcp'],text=True).strip() == '127.0.0.1:3320'
    process = subprocess.Popen(['java','-jar',sys.argv[1],'--server.port=18320','--spring.profiles.active=demo',
        '--spring.datasource.url=jdbc:mysql://127.0.0.1:3320/skubridge?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true'])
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

