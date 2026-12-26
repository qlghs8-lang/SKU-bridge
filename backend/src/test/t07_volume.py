"""T07 volume regression. Requires a fresh isolated demo server on 18337."""
import json
from time import perf_counter
from urllib.request import Request, urlopen
from urllib.error import HTTPError
from statistics import median
from uuid import uuid4


def api(path, body=None, method='GET'):
    req = Request('http://127.0.0.1:18337/api/' + path,
                  json.dumps(body).encode() if body else None,
                  {'Content-Type': 'application/json'}, method=method)
    with urlopen(req, timeout=60) as response:
        return json.load(response)


def batch(i):
    return dict(storeCode='A' if i < 50 else 'B', items=[
        dict(externalProductId=f'V{n}', externalOptionId='DEFAULT',
             sourceSkuCode=f'C{n % 5000}', name='테스트', color='BLUE',
             size='L', barcode=f'009{n:05}')
        for n in range(i*100, i*100+100)])


def validate(data):
    return api('imports/validate', data, 'POST')


def apply(job):
    return api(f"imports/{job['jobId']}/apply", method='POST')


assert __debug__
initial = api('dashboard')
assert initial['totalSkus'] == 1 and not initial['recentJobs']
too_many = batch(0)
too_many['items'].append(batch(1)['items'][0])
try:
    validate(too_many)
    raise AssertionError('101 rows accepted')
except HTTPError as error:
    assert error.code == 400
assert api('dashboard') == initial
print('101 rejected')
times = []
ids = set()
for i in range(100):
    start = perf_counter()
    job = validate(batch(i))
    mid = perf_counter()
    action = 'CREATE' if i < 50 else 'AUTO_MAP'
    assert job['counts'][action] == 100, job['counts']
    if i in (0, 99):
        assert api('dashboard')['totalSkus'] == 1 + i*100
        mid = perf_counter()
    result = apply(job)
    end = perf_counter()
    if i not in (0, 99):
        times.append((mid-start, end-mid))
    assert len(result['rows']) == 100
    for row in result['rows']:
        assert row['appliedAction'] == action and row['skuId']
        ids.add(row['skuId'])
    assert len(ids) == (i+1)*100
    if i % 10 == 9:
        print(i+1, 'batches', len(ids), 'SKUs')
print('median seconds validate/apply', *map(median, zip(*times)))

# Post-load checks
d = api('dashboard')
assert (d['appliedJobs'], d['appliedRows'], d['autoMappedRows'],
        d['totalSkus'], d['autoMappingRate']) == (100, 10000, 5000, 10001, 50)
assert len(d['recentJobs']) == 5
assert apply(dict(jobId=d['recentJobs'][0]['jobId']))['status'] == 'APPLIED'
assert api('dashboard') == d
assert api('audit-logs?size=1')['total'] == 10200
last = api('audit-logs?action=APPLY_ROW&page=99&size=100')
assert last['total'] == 10000 and len(last['items']) == 100
for n in [0, 2500, 4999]:
    path = f'products/search?type=SOURCE&query=C{n}'
    both = api(path)
    assert both['matchStatus'] == 'AMBIGUOUS' and len(both['items']) == 2
    b = api(path+'&storeCode=B')
    assert b['matchStatus'] == 'UNIQUE'
    assert b['items'] == api(f'products/search?type=BARCODE&query=009{5000+n:05}')['items']
print('dashboard, audit and search passed')
repeat = validate(batch(99))
assert repeat['counts']['UNCHANGED'] == 100
apply(repeat)
assert api('dashboard')['unchangedRows'] == 100
bad = batch(100)
for i, item in enumerate(bad['items']):
    item.update(sourceSkuCode=f'X{i}', barcode=f'009{i:05}')
conflict = validate(bad)
assert all(r['errorCode'] == 'BARCODE_CONFLICT' for r in conflict['rows'])
apply(conflict)
assert api('dashboard')['openExceptions'] == 100
case = api('exceptions?page=4&size=20')['items'][-1]
path = f"exceptions/{case['id']}"
edited = api(path, dict(workingPayload=dict(case['workingPayload'], barcode='007777777'),
                        version=case['version'], reason='volume'), 'PATCH')
retry = dict(requestId=str(uuid4()), version=edited['version'])
resolved = api(path+'/retry', retry, 'POST')
assert resolved['status'] == 'RESOLVED' and api(path+'/retry', retry, 'POST') == resolved
d = api('dashboard')
assert (d['openExceptions'], d['resolvedExceptions'], d['totalSkus'],
        d['appliedRows'], d['autoMappedRows']) == (99, 1, 10002, 10200, 5000)
assert api('imports?page=1&size=100')['total'] == 102
print('PASS volume')
