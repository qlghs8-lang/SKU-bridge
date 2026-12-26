# 인수 테스트

각 테스트는 독립 DB seed 또는 명시된 순서로 실행. fixture는 가상 데이터. Unit: 순수 planner 규칙, hash, normalize. Integration: 실제 MySQL/Flyway, transaction, unique, lock. H2 결과로 MySQL 동시성 검증을 대체하지 않는다. 환경 문제로 자동 테스트 불가 시 수동 절차/결과를 구분하고 미검증 사항을 기록.

| ID | 입력/절차 | 기대 결과 |
|---|---|---|
| TC01 | A seed 이후 신규 B fixture preview | SKU/매핑/바코드 개수 불변, job/rows만 생성 |
| TC02 | B 신규 P000002 | CREATE, target P000002 |
| TC03 | B P000001, 기존 A P000001 | AUTO_MAP, target EC-B-hash, A/원본 코드 불변 |
| TC04 | 동일 job apply 2회 및 새 preview/reimport | 동일 job 결과 재사용; 새 job은 정상 반영 행 UNCHANGED, SKU 수 불변 |
| TC05 | 같은 identity 이름 변경만 | UPDATE_NAME, target/ID 유지, version 증가 |
| TC06 | B 기존 코드와 다른 identity 충돌 | REVIEW SOURCE_CODE_CONFLICT |
| TC07 | A 바코드를 B 신규 SKU에 사용 | REVIEW BARCODE_CONFLICT, 자동 연결 없음 |
| TC08 | missing code, malformed barcode, 동일 batch identity payload 충돌, 동일 code/barcode 다른 identity | REVIEW 각각 INVALID_FIELD/BATCH_IDENTITY_CONFLICT/SOURCE_CODE_CONFLICT/BARCODE_CONFLICT; 동일 정규화 payload 반복은 SKIP |
| TC09 | P000001 SOURCE 검색(A/B 연동 후), store B filter, 미등록 검색 | AMBIGUOUS → UNIQUE; 없는 값 NOT_FOUND; 선행 0 barcode 유지 |
| TC10 | 신규 alias, 같은 SKU 반복, 다른 SKU 동일 alias | 등록 성공, 멱등, 409; 기존 alias 보존 |
| TC11 | B barcode 충돌 예외 workingPayload 수정 후 retry | 원본 불변, 신규 SKU 생성, RESOLVED, attempt=1, audit 남음 |
| TC12 | 오류 유지 상태 retry, 동일 requestId 반복, 해결 후 새 요청 | OPEN 및 최신 오류, attempt 1회만 증가, RESOLVED 재요청 409/무변경 |
| TC13 | 예외 version 불일치, OPEN 다른 예외와 충돌 | 409 VERSION_CONFLICT, 또는 OPEN_EXCEPTION_CONFLICT(업무 실패) |
| TC14 | 서로 다른 job에서 같은 신규 코드 preview 후 하나 apply, 나머지 apply | 두 번째 409 STALE_PREVIEW, 재검증 후 안전 처리 |
| TC15 | 동시 apply 동일 job / 서로 다른 job | guard로 직렬화, 중복/유일성 위반 없음. 두 job은 결과에 따라 stale 처리 |
| TC16 | 테스트에서 apply 중간 저장 후 강제 예외 발생 | SKU/매핑/alias/audit/업무예외 모두 rollback, job PREVIEWED |
| TC17 | 감사 로그 조회, 수정 전후, 재처리 결과, actor/correlation | 실제 변경 일치, 예외 수정 및 실패/성공 재시도 기록; 로그 수정 API 없음 |
| TC18 | B fixture 적용 후 dashboard, 예외 하나 해결 후 재조회 | 최초 적용 건수 유지, OPEN 감소/RESOLVED 증가/SKU 증가, rate 정확 |
| TC19 | 기존 identity의 코드/옵션 변경, 신규 미등록 barcode 요청 | REVIEW IDENTITY_CHANGE; 생략 barcode는 삭제하지 않음 |
| TC20 | 다른 코드가 이미 생성 후보 target과 충돌 | 다음 deterministic attempt 선택, 원본 유지; 10회 소진 시 REVIEW |

## 최소 시연 fixture 예상값
A seed 1 SKU(P000001, barcode 000123450001). B batch 4행: AUTO_MAP 1, CREATE 1, REVIEW 2. Apply 후 SKU=3, appliedJobs=1, appliedRows=4, autoMappedRows=1, openExceptions=2, resolvedExceptions=0, autoMappingRate=25%. B3의 barcode를 000123450004로 수정 후 retry → SKU=4, OPEN=1, RESOLVED=1, 최초 적용 지표 동일. seed는 import job을 만들지 않는 가정. `fixtures/expected.json` 참고.
