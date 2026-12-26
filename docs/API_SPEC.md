# REST API 계약 v1

Base `/api`, JSON UTF-8, 시간 ISO-8601 UTC. ID는 JSON number(로컬 소규모), version number. 목록은 `items,page,size,total` (page 0-based, size 기본 20 최대 100). 잘못된 query/JSON 400, 리소스 없음 404, 상태/제약 충돌 409, 예상치 못한 기술 오류 500. 공통 오류 `{ "code":"STALE_PREVIEW", "message":"새 사전 검증이 필요합니다", "details":{} }`. 업무 검증 REVIEW는 HTTP 성공 응답 내 행 결과. 예외 입력 payload는 개인정보 없음.

| Method | Path | Request / 결과 |
|---|---|---|
| GET | /mock/stores | stores 목록 |
| GET | /mock/stores/{code}/products | fixture 형식 {storeCode,items} |
| POST | /imports/validate | {storeCode,items} → 201 preview result |
| POST | /imports/{jobId}/apply | body 없음 → 200 applied result 또는 409 STALE_PREVIEW |
| GET | /imports | status,storeCode,page,size → 목록 |
| GET | /imports/{jobId} | preview/applied rows |
| GET | /products/search | query,type=ANY,storeCode? → {matchStatus,items} |
| GET | /skus/{id} | SKU 및 매핑/alias 상세 |
| POST | /skus/{id}/identifiers | {barcode,reason} → 200 SKU 상세 또는 409 BARCODE_CONFLICT |
| GET | /exceptions | status,errorCode,page,size → 목록 |
| GET | /exceptions/{id} | 예외 상세 |
| PATCH | /exceptions/{id} | {workingPayload,reason,version} → 200 갱신 상세 |
| POST | /exceptions/{id}/retry | {version,requestId} → 200 재검증 결과 및 최신 예외 |
| GET | /audit-logs | action,targetType,from,to,correlationId,page,size → 목록 |
| GET | /dashboard | 지표 및 최근 작업 |

## Preview 요청 예시
```json
{"storeCode":"B","items":[{"externalProductId":"B1","externalOptionId":"BL-L","sourceSkuCode":"P000001","name":"와이드 데님","color":"BLUE","size":"L","barcode":"000123450002"}]}
```
## Preview 응답 예시 (hash 자리만 설명용)
```json
{"jobId":2,"status":"PREVIEWED","rows":[{"rowNo":1,"action":"AUTO_MAP","errorCode":null,"message":"대상 코드 중복, 별도 코드 제안","sourceSkuCode":"P000001","proposedTargetCode":"EC-B-<20hex>","skuId":null}],"counts":{"CREATE":0,"AUTO_MAP":1,"UPDATE_NAME":0,"UNCHANGED":0,"REVIEW":0,"SKIP":0}}
```
실제 출력은 REQUIREMENTS의 해시 값. Action enum CREATE/AUTO_MAP/UPDATE_NAME/UNCHANGED/REVIEW/SKIP. Error codes: INVALID_FIELD, BATCH_IDENTITY_CONFLICT, BATCH_DUPLICATE, SOURCE_CODE_CONFLICT, BARCODE_CONFLICT, IDENTITY_CHANGE, TARGET_CODE_EXHAUSTED, OPEN_EXCEPTION_CONFLICT. BATCH_DUPLICATE는 SKIP reason으로 사용. 정상 action의 errorCode null.

Apply 결과는 동일 job/rows 구조 + status APPLIED, rows에 appliedAction, appliedTargetCode, skuId, exceptionId(해당 시), appliedAt. Preview 스냅샷 유지. 실제 자동 매핑은 apply 이후에만 영속화. 재호출은 기존 결과. 409 STALE_PREVIEW면 기존 job은 유지하고 새 validate 필요.

## SKU 검색 예시
`GET /products/search?query=P000001&type=SOURCE` → `{matchStatus:"AMBIGUOUS",items:[...]}`. type INTERNAL/TARGET/SOURCE/BARCODE/ANY. 각 item: skuId,internalSkuCode,name,color,size,storeCode,externalProductId,externalOptionId,sourceSkuCode,targetCode,barcodes[]. storeCode filter는 매핑의 store에 적용. query 빈 값은 400. 최대 100개 후보; 초과 시 `truncated:true`와 AMBIGUOUS 반환, 필터 요구. 단일 결과라도 선택은 조회 목적.

## 예외
상세: id,importRowId,storeCode,originalPayload,workingPayload,errorCode,status,attemptCount,version,latestReason,createdAt,resolvedAt. PATCH는 workingPayload 전체 교체(원본 및 store 불변), 필드 구조가 잘못되면 400. 내용 오류는 retry 단계에서 분류. `requestId`는 클라이언트 UUID; 동일 ID 결과 재호출은 원래 outcome 반환, 현재 예외 상세는 최신 상태로 조회 가능. stale version 409 VERSION_CONFLICT. RESOLVED 신규 retry는 409 ALREADY_RESOLVED(변경 없음). 같은 requestId 재호출은 version 검사보다 먼저. Retry 응답 `{requestId,action,errorCode,skuId,exceptionId,status,attemptCount,version}`. 원 배치에서 미해결 다른 행과 충돌 시 OPEN_EXCEPTION_CONFLICT.

## Dashboard
`{appliedJobs,appliedRows,autoMappedRows,unchangedRows,openExceptions,resolvedExceptions,totalSkus,autoMappingRate,exceptionByError:[{errorCode,count}],recentJobs:[{jobId,storeCode,status,createdAt,appliedAt}]}`. rate는 0~100 숫자. 최근 작업은 preview 포함 최신 5개. 최초 적용 지표와 현재 예외 상태를 분리한다.

## Audit
각 row: id,targetType,targetId,action,actor,before,after,reason,correlationId,occurredAt. action 예: PREVIEW, APPLY_ROW, APPLY_JOB, ADD_BARCODE, EDIT_EXCEPTION, RETRY_EXCEPTION. 날짜 from 포함/to 미포함. 상세는 목록의 row 데이터로 표시 가능. 실제 인증 없음.
