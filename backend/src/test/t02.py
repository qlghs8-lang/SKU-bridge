"""Run from backend with a fresh skubridge-t02-mysql on 3318 and a packaged JAR."""
import json
from pathlib import Path
import subprocess
import sys
import time
from urllib.request import urlopen
from urllib.error import HTTPError, URLError


def sql(statement, error=None):
    result = subprocess.run([
        'docker', 'exec', '-i', 'skubridge-t02-mysql', 'sh', '-c',
        'MYSQL_PWD="$MYSQL_PASSWORD" mysql -BN -uskubridge skubridge'
    ], input=statement, capture_output=True, encoding='utf8')
    if error:
        assert result.returncode and f'ERROR {error} ' in result.stderr, result.stderr
    else:
        assert not result.returncode, result.stderr
    return result.stdout.strip()


def get(path):
    with urlopen('http://127.0.0.1:18318/api/mock/stores' + path, timeout=3) as response:
        return json.load(response)


def boot(profile):
    command = ['java', '-jar', sys.argv[1], '--server.port=18318',
               '--spring.profiles.active=' + profile,
               '--spring.datasource.url=jdbc:mysql://127.0.0.1:3318/skubridge?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true']
    if profile == 'default':
        subprocess.run(command + ['--spring.main.web-application-type=none'], check=True)
        return
    process = subprocess.Popen(command)
    try:
        for _ in range(120):
            assert process.poll() is None
            try:
                stores = get('')
                break
            except URLError:
                time.sleep(.25)
        else:
            raise TimeoutError()
        assert [s['code'] for s in stores['items']] == ['A', 'B']
        for code, file in [('A', 'seed-a'), ('B', 'import-b')]:
            assert get(f'/{code}/products') == json.loads(
                Path(f'../fixtures/{file}.json').read_text(encoding='utf8'))
        try:
            get('/X/products')
            raise AssertionError('unknown store')
        except HTTPError as exc:
            assert exc.code == 404
        process.wait(timeout=2)
    except subprocess.TimeoutExpired:
        pass  # Wait for ApplicationRunner after the HTTP server starts.
    finally:
        if process.poll() is None:
            process.terminate()
        process.wait()


tables = 'stores skus source_mappings barcode_aliases import_jobs import_rows exception_cases retry_attempts audit_logs'.split()
counts = ';'.join('select count(*) from ' + table for table in tables)
snapshot = ';'.join('select * from ' + table + ' order by id' for table in tables)
boot('default')
assert sql(counts).split() == ['0'] * 9
assert sql('select id from write_guard') == '1'
boot('demo')
assert sql(counts).split() == ['2', '1', '1', '1'] + ['0'] * 5
first = sql(snapshot)
boot('demo')
assert first == sql(snapshot)
assert sql("""select code,external_product_id,external_option_id,source_sku_code,target_code,barcode
             from source_mappings m join stores s on m.store_id=s.id
             join barcode_aliases b on b.sku_id=m.sku_id""").split() == [
                 'A', 'A1', 'BK-M', 'P000001', 'P000001', '000123450001']
print('PASS default, demo x2, mock A/B, 404')

setup = """start transaction; select id from write_guard where id=1 for update;
set @a=(select id from stores where code='A'), @sku=(select id from skus);
insert into skus values(null,'test','x','x',0,now(),now()); set @new=last_insert_id();
insert into import_jobs values(null,@a,'PREVIEWED',now(),null); set @job=last_insert_id();
insert into import_rows(id,job_id,row_no,original_payload,preview_plan) values(null,@job,1,'{}','{}');
set @row=last_insert_id();
insert into exception_cases(import_row_id,original_payload,working_payload,error_code,status,created_at)
values(@row,'{}','{}','INVALID_FIELD','OPEN',now()); set @ex=last_insert_id();
insert into retry_attempts values(null,@ex,'req','{}',now());
"""
mapping = 'insert into source_mappings values(null,@a,'
for stmt in [
    "insert into stores values(null,'A','x')",
    mapping + "@sku,'X','X','X','X',now())",
    mapping + "@new,'A1','BK-M','X','X',now())",
    mapping + "@new,'X','X','P000001','X',now())",
    mapping + "@new,'X','X','X','P000001',now())",
    "insert into barcode_aliases values(null,@new,'000123450001',now())",
    "insert into import_rows(job_id,row_no,original_payload,preview_plan) values(@job,1,'{}','{}')",
    """insert into exception_cases(import_row_id,original_payload,working_payload,error_code,status,created_at)
       values(@row,'{}','{}','INVALID_FIELD','OPEN',now())""",
    "insert into retry_attempts values(null,@ex,'req','{}',now())",
]:
    sql(setup + stmt, 1062)
sql(setup + mapping + "@new,'a1','BK-M','p000001','p000001',now()); rollback")
sql(setup + "insert into barcode_aliases values(null,-1,'123',now())", 1452)
sql(setup + "delete from skus where id=@new or id=@sku", 1451)
sql(setup + "insert into import_jobs values(null,@a,'BAD',now(),null)", 3819)
sql(setup + "update exception_cases set status='BAD' where id=@ex", 3819)
sql(setup + mapping + "@new,'X',null,'X','X',now())", 1048)
assert first == sql(snapshot)
print('PASS 9 UNIQUE, FK, RESTRICT, both CHECKs, NOT NULL, ascii_bin, rollback')
