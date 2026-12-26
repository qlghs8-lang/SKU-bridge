# SKU-bridge — Codex 작업 지침

## 목표와 우선순위
- 2026-12-28 면접용 로컬 PoC. 12/26~27 구현 및 시연 준비. 실제 EC-Monitor/셀메이트 내부 구조나 API를 사용하지 않는다.
- 문서 우선순위: REQUIREMENTS → DATABASE/API_SPEC → ARCHITECTURE → TEST_CASES → TASKS. 충돌 시 임의 구현 금지, 차이와 해결안을 먼저 보고한다.
- P0: 상품 사전 검증, 자동 매핑/멱등성, 통합 식별, 예외 재처리, 감사 로그, 최소 대시보드. 선택 기능은 추가하지 않는다.

## 세션 규칙
1. 매 세션 시작 시 현재 파일과 git status를 먼저 확인하고 AGENTS.md, docs/TASKS.md, docs/CONTEXT.md, docs/DECISIONS.md 및 해당 작업의 명세를 읽는다. CONTEXT.md와 DECISIONS.md는 각각 기획 배경과 결정 근거를 설명하며 상세 개발 명세를 대체하지 않는다.
2. 한 세션에 TASKS의 한 작업 단위만 수행한다. 기존 파일을 검사하고 최소 변경한다. 관계 없는 리팩터링 금지.
3. 가정으로 API/DB 규격을 바꾸지 않는다. 변경 필요 시 이유와 영향, 대안을 제시하고 승인을 기다린다.
4. 작업 단위의 테스트를 직접 실행한다. 실행 못 했으면 이유와 미검증 범위를 기록한다. 테스트 실패를 숨기거나 완료로 표시하지 않는다.
5. 작업 종료 시 변경 파일, 실행 명령/결과, 미해결 사항, 다음 작업을 보고하고 TASKS.md의 체크리스트 및 작업 기록을 갱신한다.
6. 기존 사용자 수정사항을 덮어쓰지 않는다. 외부 서비스 호출, 실제 고객 데이터, 비밀키, 자동 push, 강제 삭제 금지.
7. UI는 실제 API 응답 기반. 지표/성공 결과를 하드코딩하지 않는다. Mock 입력만 허용한다.
8. 프로젝트 범위나 설계를 변경하기 전에 docs/DECISIONS.md에서 관련 결정과 대안, 한계를 확인한다.

## 기술 기준
Java 17, Spring Boot 3.5.x 호환 안정 패치, Maven Wrapper, MySQL 8.0, JPA, Flyway, React/Vite, MUI 기본 컴포넌트, npm lockfile. 초기화 세션에서 실제 사용 가능한 호환 버전을 확인하고 고정한다. OpenAPI는 호환 버전 확인 후 적용, 불가능하면 API_SPEC으로 대체. Docker Compose는 MySQL만 필수, 앱은 로컬 실행 우선.

## 데이터 안전
- 외부 식별 키 (store_id, external_product_id, external_option_id)는 불변. 외부 코드를 덮어쓰지 않는다.
- 다른 쇼핑몰의 동일 코드만으로 같은 실물 SKU라고 추론하지 않는다.
- 검증은 상품/매핑/바코드를 변경하지 않는다. 적용 및 재처리는 서버에서 재검증한다.
- preview의 작업·행·감사 로그 저장만 REPEATABLE_READ 트랜잭션에서 잠금을 생략한다. 그 외 쓰기는 트랜잭션 첫 DB 작업으로 write_guard를 잠근다. 적용 시 잠금 후 재검증한다. UNIQUE 제약조건을 최종 방어선으로 둔다.
- 감사 로그는 append-only. 민감 정보는 저장하지 않는다.

## 완료 조건
명세의 인수 테스트 통과, 빈 DB에서 초기화 재현, 실제 API와 연결된 5개 화면, README 실행법, DEMO 시나리오 확인. 기능이 부족해도 결과를 과장하지 않는다.
