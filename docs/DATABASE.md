# DB 설계 (MySQL 8.0 / Flyway)

설계 선택: SKU 단위로 이름/색상/사이즈 저장, 별도 product 테이블 생략. 매핑 하나당 하나의 SKU(1:1)로 제한. 이로써 쇼핑몰 간 동일 실물 상품 자동 병합을 피한다. 총 10개 테이블(잠금/재처리 이력 포함). BIGINT auto_increment PK 기본, 시간 DATETIME(6) UTC, code/id/barcode는 ASCII `ascii_bin` collation(검증 시 trim, 대소문자 보존), 일반 텍스트 utf8mb4. JSON은 실제 JSON column. NOT NULL 기본, 선택 필드는 명시. 외래키 삭제 RESTRICT. Flyway V1 schema, demo 프로필 초기 데이터는 별도 seed service 또는 명시적 fixture load; JPA ddl-auto=validate.

| Table | 주요 컬럼 및 제약 |
|---|---|
| stores | id PK, code VARCHAR(16) UQ, name VARCHAR(100) |
| skus | id PK, name VARCHAR(200), color VARCHAR(50), size VARCHAR(50), version BIGINT DEFAULT 0, created_at, updated_at; 내부 표시번호 SKU-{id}는 계산값 |
| source_mappings | id PK, store_id FK, sku_id FK UQ, external_product_id VARCHAR(64), external_option_id VARCHAR(64), source_sku_code VARCHAR(64), target_code VARCHAR(64) UQ, created_at; UQ(store_id,external_product_id,external_option_id), UQ(store_id,source_sku_code), INDEX(source_sku_code) |
| barcode_aliases | id PK, sku_id FK, barcode VARCHAR(32) UQ, created_at |
| import_jobs | id PK, store_id FK, status VARCHAR(16) PREVIEWED/APPLIED, created_at, applied_at nullable |
| import_rows | id PK, job_id FK, row_no INT, original_payload JSON, normalized_payload JSON nullable, preview_plan JSON, applied_action VARCHAR(24) nullable, applied_error_code VARCHAR(48) nullable, applied_target_code VARCHAR(64) nullable, applied_sku_id FK nullable; UQ(job_id,row_no) |
| exception_cases | id PK, import_row_id FK UQ, original_payload JSON, working_payload JSON, error_code VARCHAR(48), status VARCHAR(16) OPEN/RESOLVED, attempt_count INT DEFAULT 0, version BIGINT DEFAULT 0, created_at, resolved_at nullable, latest_reason VARCHAR(500) nullable; INDEX(status,error_code) |
| retry_attempts | id PK, exception_id FK, request_id VARCHAR(64), outcome_json JSON, created_at; UQ(exception_id,request_id) |
| audit_logs | id PK, target_type VARCHAR(32), target_id BIGINT nullable, action VARCHAR(48), actor VARCHAR(32), before_json JSON nullable, after_json JSON nullable, reason VARCHAR(500) nullable, correlation_id VARCHAR(64), occurred_at; INDEX(occurred_at), INDEX(correlation_id) |
| write_guard | id INT PK; seed id=1 in migration; SELECT FOR UPDATE |

## ERD
```mermaid
erDiagram
 STORES ||--o{ SOURCE_MAPPINGS : owns
 SKUS ||--|| SOURCE_MAPPINGS : maps
 SKUS ||--o{ BARCODE_ALIASES : identifies
 STORES ||--o{ IMPORT_JOBS : receives
 IMPORT_JOBS ||--o{ IMPORT_ROWS : contains
 IMPORT_ROWS ||--o| EXCEPTION_CASES : raises
 EXCEPTION_CASES ||--o{ RETRY_ATTEMPTS : tracks
```
Audit is polymorphic by target_type/id; no FK. Guard independent. SKU always created with mapping in same transaction. barcode alias and mapping immutable except additions; SKU name changes bump version. Exception edits/retry bump version. Dashboard counts from persisted rows, not log count.

## 주의
- MySQL UNIQUE permits multiple NULLs: identity/target/barcode fields NOT NULL, optional barcode absence represented by no alias row. DEFAULT option ID never null.
- 문자 비교와 해시 생성 규칙은 동일한 정규화 규칙 사용. Source IDs are case sensitive. No numeric coercion for barcode or external ID.
- 최초 적용 스냅샷과 재처리 결과를 분리. 재처리 성공해도 import_rows.applied_action은 REVIEW 그대로.
- 원본 payload와 감사 로그 보존은 PoC 기준. 운영 적용 시 보존 기간/접근 제어/PII 정책 필요.
