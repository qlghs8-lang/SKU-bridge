# 기능 요구사항 / 인수 조건

## 공통 모델
SKU = 색상/사이즈 등 판매 단위. 입력 필드: storeCode(배치 단위), externalProductId, externalOptionId, sourceSkuCode, name, color, size, barcode(선택). 옵션 없음은 명시적 `DEFAULT`. ID/코드는 ASCII 영문/숫자/._- (1~64), storeCode 1~16 대문자/숫자/-; barcode 숫자 문자열 1~32(선행 0 유지). 이름 1~200, 옵션 라벨 1~50, 미지정 옵션 라벨은 DEFAULT. 모든 필드는 앞뒤 공백 제거, 대소문자 유지. 빈 barcode는 null. 원본 JSON과 정규화 값은 구분. 검증 가능한 잘못된 행은 전체 요청을 막지 않고 예외로 분류. 요청 구조 오류(잘못된 JSON, 없는 store)는 400/404. 배치 최대 100행.

## F01 사전 검증
- 단일 판매처/배치의 입력을 저장하고 기존 등록 데이터와 비교, 행별 action/errorCode, 제안 targetCode, 검증 근거 반환. SKU/매핑/바코드는 변경하지 않는다. PREVIEWED 작업/행/검증 감사 로그 저장은 허용.
- 분류 순서: 필수값/형식 → 배치 내 동일 identity(키) 중복/충돌 → 기존 identity 검사 → 동일 판매처 sourceSkuCode 충돌 → barcode 충돌 → targetCode 할당. 유효하지 않은 행은 예약하지 않는다.
- 같은 배치에서 동일 identity가 서로 다른 정규화 payload를 가지면 관련 모든 행 REVIEW(BATCH_IDENTITY_CONFLICT). 동일 payload의 반복은 첫 행을 대표로 검증하고 후속 행은 BATCH_DUPLICATE(SKIP); 대표 행이 실패해도 중복 행을 별도 처리하지 않는다. 동일 판매처 내 서로 다른 identity가 같은 sourceSkuCode를 사용하면 해당 배치 행 모두 REVIEW(SOURCE_CODE_CONFLICT). 동일 barcode를 서로 다른 identity가 요구하면 관련 배치 행 모두 REVIEW(BARCODE_CONFLICT). 기존 데이터는 변경하지 않는다.
- 정상 신규 CREATE, 판매처 간 target 코드 충돌 AUTO_MAP, 동일 identity/동일 내용 UNCHANGED, 이름만 변경 UPDATE_NAME. 기존 identity의 sourceSkuCode, color, size, 새/다른 barcode 변경은 REVIEW(IDENTITY_CHANGE); barcode가 생략되면 기존 등록 바코드를 삭제하지 않는다. 입력 barcode가 이미 해당 SKU의 alias라면 변경으로 간주하지 않는다.
- 신규 행은 barcode가 다른 SKU에 등록되면 REVIEW. 실제 동일 상품일 가능성이 있어도 자동 병합하지 않는다.
- 같은 판매처에서 sourceSkuCode가 다른 identity에 이미 사용되면 REVIEW. 신규 코드가 대상 시스템에서 이미 사용되면 아래 F02 적용.

## F02 자동 매핑 / 중복 방지
- 외부 identity = (store_id, external_product_id, external_option_id). 신규 identity당 신규 내부 SKU 생성. 다른 쇼핑몰 동일 상품의 자동 병합은 범위 밖.
- 기존 매핑의 targetCode는 유지. 신규는 sourceSkuCode가 대상 전역에서 미사용이면 그대로 사용, 사용 중이면 `EC-{storeCode}-{hash}` 생성. hash = UTF-8 `storeCode|externalProductId|externalOptionId|attempt` SHA-256 소문자 hex 앞 20자, attempt=0..9, 첫 미사용 후보 선택. 실패 시 REVIEW(TARGET_CODE_EXHAUSTED). 코드 최대 64자, ASCII 가상 대상 규격. 배치 내 앞서 승인된 후보까지 가상 예약하여 재충돌 방지.
- 내부 SKU ID와 대상 코드, 외부 원본 코드 구분. 내부 표시 번호 `SKU-{id}`. 원본 및 과거 매핑 보존. targetCode는 생성 후 변경 불가.
- 적용 API는 작업 ID로만 호출. 전역 write_guard 잠금 후 같은 규칙/순서로 재검증하여 검증 결과(action, errorCode, proposedTargetCode, 관련 기존 SKU/매핑/버전)가 달라지면 전체 409 STALE_PREVIEW, 새 검증 필요. 이미 APPLIED면 저장된 기존 결과 반환.
- 한 배치 적용은 단일 트랜잭션. 정상/자동 매핑/이름 수정 반영, REVIEW행 예외 생성, UNCHANGED/SKIP은 데이터 변경 없음. 기술 실패 시 전체 rollback, 작업 PREVIEWED 유지. 예외는 업무상 정상 결과라 유효 행과 함께 커밋. 같은 작업 재적용 시 추가 생성 없음.

## F03 통합 식별
- 내부 SKU 번호, targetCode, sourceSkuCode, barcode에 대해 정확 일치 검색. type=ANY/INTERNAL/TARGET/SOURCE/BARCODE, storeCode 선택. ANY는 일치 결과를 SKU ID로 중복 제거. 0건 NOT_FOUND, 1건 UNIQUE, 2건 이상 AMBIGUOUS와 후보 목록. 상품명 검색은 필수 아님.
- 외부 sourceSkuCode 중복을 임의로 선택하지 않는다. 판매처 조건으로 좁히거나 사용자가 SKU 선택. 선택은 조회 목적이며 자동 매핑을 뜻하지 않는다.
- SKU 상세에서 식별자 목록 확인, 확인한 관리자가 barcode alias 추가. 다른 SKU에 연결된 바코드는 409, 같은 SKU 재등록은 멱등 처리. 기존 alias 삭제/이동/병합은 제외.

## F04 예외 관리 / 재처리
- 적용된 REVIEW행당 예외 1건 생성. originalPayload 불변, workingPayload 별도, errorCode, status(OPEN/RESOLVED), attemptCount, version, createdAt, resolvedAt 저장. 예외 상세에는 원본/현재 값, 오류 원인, 수정 근거 표시.
- OPEN에서만 workingPayload 수정(사유 필수, version 확인). storeCode는 변경 금지. 아직 반영되지 않은 행의 오류 값을 수정 가능. 기존 SKU의 불변 필드 수정은 불가; 올바른 입력으로 고치는 것은 가능. 수정만으로 해결 상태가 되지 않는다.
- 재처리 요청은 version 및 requestId 필요. write_guard 잠금, 기존 requestId 결과 먼저 확인; 동일 요청 재전송은 기존 결과 반환. 현재 workingPayload를 단일 행으로 재검증. 배치 충돌 해소를 위해 원 배치의 다른 미해결 행도 검토: 동일 키/코드/barcode를 다른 OPEN 예외가 주장하면 REVIEW 유지, 동일 identity + 동일 payload 중복 주장도 수동으로 구분할 수 있도록 수정 필요. 다른 예외 수정은 해당 예외의 원본 보존.
- CREATE/AUTO_MAP/UPDATE_NAME/UNCHANGED 성공 시 RESOLVED; REVIEW면 OPEN, 최근 오류 갱신. 시도 횟수는 실제 커밋된 요청만 1 증가. 실패한 업무 재검증도 결과와 audit 기록; 기술 실패는 rollback. RESOLVED 재처리는 변경 없음. 원래 import_rows 결과는 스냅샷으로 유지.
- 해결할 수 없는 실제 동일 상품/잘못된 과거 바코드 등의 경우 미해결로 남긴다. 자동 덮어쓰기/삭제/병합하지 않는다.

## F05 감사 로그
- 검증, 적용(행별 결과), alias 등록, 예외 수정 및 재처리(실패/성공) 기록. 대상 유형/id, action, actor=LOCAL_OPERATOR 또는 SYSTEM, occurredAt(UTC), before/after JSON, reason, correlationId. 적용/수정/재처리 데이터와 동일 트랜잭션. 로그 변경/삭제 API 없음. 기술 실패는 일반 애플리케이션 로그에 기록(롤백된 감사 로그를 영속화했다고 주장하지 않음).
- 조회: action, targetType, 날짜, correlationId 필터, 최신순 페이지. 개인정보/비밀 없음. 인증 제외로 actor는 실제 사용자 인증 증거가 아니다.

## F06 대시보드
- 실제 DB 집계 API: appliedJobs, appliedRows(최초 적용된 입력 행 수, SKIP 포함), autoMappedRows(최초 AUTO_MAP 행 수), unchangedRows, openExceptions, resolvedExceptions, totalSkus, exceptionByError(OPEN 기준), recentJobs(최신 5개). 각 카운트 정의를 UI에 표기. 예외 해결 이후 최초 적용 결과는 바뀌지 않으며 OPEN/RESOLVED만 변화한다. 자동 매핑율=autoMappedRows/appliedRows (0이면 0), 성공률로 오인하지 않는다.
- 시연 화면: 대시보드, 연동 검증/적용, 상품 식별, 예외 관리, 감사 로그. 공통 에러/로딩/빈 목록, 적용 재클릭 방지, 검색 필터 제공.
