"""TC18. Run from backend with the demo JAR on a fresh dedicated MySQL on 3322."""
import json
from uuid import uuid4
from urllib.request import Request, urlopen


def api(path, body=None, method='GET'):
    req = Request('http://127.0.0.1:18322/api/' + path,
                  json.dumps(body).encode() if body else None,
                  {'Content-Type': 'application/json'}, method=method)
    with urlopen(req, timeout=10) as response:
        return json.load(response)


def check(jobs, rows, mapped, unchanged, opened, resolved, skus, rate, errors):
    data = api('dashboard')
    assert data == dict(appliedJobs=jobs, appliedRows=rows, autoMappedRows=mapped,
        unchangedRows=unchanged, openExceptions=opened, resolvedExceptions=resolved,
        totalSkus=skus, autoMappingRate=rate, exceptionByError=errors,
        recentJobs=api('imports?size=5')['items']), data
    print(jobs, rows, mapped, unchanged, opened, resolved, skus, rate)


assert not api('dashboard')['recentJobs']
check(0,0,0,0,0,0,1,0,[])
batch = api('mock/stores/B/products')
job = api('imports/validate', batch, 'POST')
check(0,0,0,0,0,0,1,0,[])
apply = f"imports/{job['jobId']}/apply"
api(apply, method='POST')
api(apply, method='POST')
invalid = dict(errorCode='INVALID_FIELD', count=1)
check(1,4,1,0,2,0,3,25,[dict(errorCode='BARCODE_CONFLICT',count=1), invalid])
case = api('exceptions?errorCode=BARCODE_CONFLICT')['items'][0]
path = f"exceptions/{case['id']}"
edited = api(path, dict(workingPayload=dict(case['workingPayload'], barcode='000123450004'),
                        version=case['version'], reason='TC18'), 'PATCH')
retry = dict(requestId=str(uuid4()), version=edited['version'])
assert api(path+'/retry', retry, 'POST')['status'] == 'RESOLVED'
check(1,4,1,0,1,1,4,25,[invalid])
batch['items'] = batch['items'][:1] * 2
for _ in range(5):
    job = api('imports/validate', batch, 'POST')
assert job['counts']['SKIP'] == job['counts']['UNCHANGED'] == 1
api(f"imports/{job['jobId']}/apply", method='POST')
check(2,6,1,1,1,1,4,100/6,[invalid])
print('PASS TC18')
