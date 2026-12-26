# 아키텍처

## 구성
브라우저 React/Vite/MUI → REST → Spring Boot 모듈형 모놀리스 → MySQL. Docker Compose로 DB 기동. Backend localhost:8080, frontend localhost:5173, DB host 3307(컨테이너 3306, 충돌 시 문서화하여 변경). Vite proxy `/api` → backend, 외부 공개 금지. DB/앱 시간 UTC, UI Asia/Seoul 표시. 개발용 seed는 demo 프로필에서만 실행.

```mermaid
flowchart LR
 A[Mock A/B or fixture] --> I[Import adapter]
 I --> V[Validation planner]
 V --> P[Persist preview]
 P --> W[Apply under lock]
 W --> M[SKU / Mapping / Barcode]
 W --> E[Exception]
 E --> R[Correct and retry]
 R --> V
 W --> L[Audit]
 R --> L
 M --> D[Dashboard]
 E --> D
```

## 패키지 예시
`com.skubridge`: common(error, config, locking), source(adapter, dto), imports(controller, service, planner), catalog(sku, mapping, identifier), exceptions(service, controller), audit, dashboard, demo. Controller는 DTO/HTTP 변환, service는 트랜잭션, planner는 순수 규칙과 읽기 스냅샷 기반으로 결과 생성. Entity 직접 응답 금지. 모듈 사이 순환 의존 금지.

## 입력 어댑터
Mock A/B는 fixture의 공통 계약을 반환. `ProductSourceAdapter` 인터페이스 및 구현 1개(Mock)만 필수. 실제 서로 다른 형식의 어댑터를 구현했다고 주장하지 않는다. JSON 입력으로 예외 재현이 가능해야 한다. 원본 API 응답의 실제 카페24 규격이라고 설명하지 않는다.

## 동시성 및 트랜잭션
- preview는 REPEATABLE_READ 읽기 스냅샷으로 계획 작성 후 job/rows/audit만 저장; write_guard는 preview에 필요 없음.
- apply/alias 추가/예외 수정/retry는 트랜잭션 시작 후 첫 DB 작업으로 singleton guard row SELECT FOR UPDATE. 잠금 이후 DB를 읽고 재검증한다. 모든 관련 쓰기 경로가 동일 순서를 지켜야 한다. 적용/재처리는 READ_COMMITTED 사용. 전역 직렬화는 소규모 PoC의 단순성 선택이며 운영 규모에서는 키별 잠금/낙관적 버전 검토 필요.
- apply는 외부 네트워크 호출 없이 단일 트랜잭션, 100행 제한. 예외 분류 자체는 rollback 대상이 아니다. DB 오류는 rollback 후 일반 오류 응답. 외부 호출을 트랜잭션 안에 넣지 않는다.
- 멱등성: source identity UNIQUE + target UNIQUE + barcode UNIQUE; job APPLIED 재호출은 결과 조회, retry requestId는 DB unique 저장. 예외 version으로 수정 충돌 방지. 변경 로그와 결과를 동일 트랜잭션에 커밋.
- preview 비교는 정렬된 행별 plan(행 번호, action/error, target, 관련 SKU id/version)의 canonical JSON 비교. hash만 사용해도 되지만 canonical 방식 명시. 실제 충돌이 없는 unrelated 데이터 변경은 무관하게 둔다.

## UI
5개 화면, 고정 사이드바, 검색/상태 필터, 테이블. Dashboard GET 결과를 다시 조회해서 반영. 검증 화면은 fixture 선택 또는 JSON textarea, preview 행별 근거/결과, 적용 버튼. 예외 상세는 원본/수정 JSON 또는 폼, 사유, 재처리. 감사는 최신순 목록/상세. 개인정보 없음.

## 범위 및 의존성
Spring Boot 3.5.x의 호환 가능한 안정 패치/Java17, Maven, JPA, Flyway(MySQL 지원 모듈 포함), MySQL driver, Validation, test starter, MySQL 통합 테스트 가능 시 Testcontainers. React/Vite/MUI, npm lockfile. 버전은 실제 설치 환경 확인 후 고정. Swagger는 호환 확인 시 추가. 별도 인증, 메시지 큐, Redis, 스케줄러 없음. 실제 대상 전송 없이 DB mapping이 결과 데이터 역할을 한다.
