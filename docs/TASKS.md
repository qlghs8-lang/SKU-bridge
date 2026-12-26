# 작업 계획 — 2026-12-26~27

모든 작업은 순서대로 수행. 완료 표시 전 인수 테스트 결과를 기록한다. 견적은 Codex 활용/기존 Windows 개발환경 기준 사람의 검토·실행 시간을 포함한 계획치이며 보장 아님. 핵심 로직을 26일에 확보하고 27일은 UI/검증/면접 준비.

| ID | 작업 | 시간 | 완료 기준 |
|---|---|---:|---|
| T01 | 프로젝트 bootstrap, Maven/Vite, Compose, Flyway | 1.5h | 빈 DB 부팅, 실제 버전/실행 명령 기록 |
| T02 | Entity/Repository/fixture/mock adapter | 1h | 제약조건 확인, seed 재현 |
| T03 | 검증 planner + 매핑 + apply lock/transaction | 3h | TC01~08, TC14~16 통과 |
| T04 | 통합 식별/alias | 1h | TC09~10 통과 |
| T05 | 예외 수정/retry + audit | 2.5h | TC11~13, TC17 통과 |
| T06 | dashboard API + 5개 UI | 3.5h | 실제 API 연결, TC18 |
| T07 | 전체 테스트/수정 | 1.5h | 빈 DB에서 전체 시연 및 테스트 |
| T08 | README/시연 녹화/면접 설명 | 1.5h | 3분 영상 또는 실제 시연, 설명 준비 |

합계 15.5h + 버퍼 2~3h. 26일 T01~T05 9h, 27일 T06~T08 6.5h + 버퍼. 시간이 부족하면 UI 디자인, Swagger, 차트 라이브러리, 테스트 자동화의 비핵심 부분을 줄인다. 6개 기능 자체는 최소 동작을 유지한다. 27일 마지막 최소 1.5h는 설명/시연 준비로 고정. 핵심 무결성 테스트를 건너뛰지 않는다. 완료하지 못한 기능은 README에 명시한다.

## 체크리스트
- [x] T01
- [x] T02
- [x] T03
- [x] T04
- [x] T05
- [x] T06
- [x] T07
  - [x] 누적 1만 행 API 회귀 검사 (t07_volume.py)
- [x] T08
  - [x] SKU-bridge 표시명 변경
  - [x] SKU-bridge 내부 식별자 변경 및 독립 기획 배경 명시

## 작업 기록

### 2026-12-26 T08 내부 명칭 정리
- Java 패키지·Maven·Compose·DB 접속 설정·테스트·문서 변경. 이전 작업 기록의 명령은 당시 이름으로 보존. 현재 실행법은 README 참고.
- docker compose config -q 및 backend에서 .\mvnw.cmd -o -f target/sku-demo/backend/pom.xml package 성공. 새 볼륨에서 첫 연결 EOF 후 healthy 확인, python src/test/t02.py target/sku-demo/backend/target/sku-bridge-0.0.1-SNAPSHOT.jar 재실행 통과. 검증 컨테이너 중지, 볼륨 보존.
- 기존 DB 이전 없음. 다음 시연 전 전체 회귀와 캡처 갱신 필요.

### 2026-12-26 T08 명칭 변경
- 화면과 문서에 SKU-bridge 적용. frontend에서 npm.cmd run build 통과. 기존 실행 환경과 DB 식별자 유지.
### 2026-12-26 T01 완료

- 빈 Git 작업 폴더에 준비 패키지를 복사했다. 다운로드 원본은 유지했다. 추가 파일은 .gitignore, compose.yaml, backend/의 pom.xml·Maven Wrapper·EcBridgeApplication.java·application.properties·V1__initial_schema.sql, frontend/의 .nvmrc·package.json·package-lock.json·vite.config.js·index.html·src/main.jsx다. README에 PowerShell 실행 순서를 추가했다. 로컬 .env는 Git에서 제외했다.
- java -version 및 .\mvnw.cmd -v 확인 결과 Temurin 17.0.17, Maven 3.9.11(전역 mvn 없음, Wrapper 3.4.0). Boot 3.5.16 BOM으로 Flyway 11.7.2 및 Connector/J 9.7.0 관리. Node 24.13.0, npm 11.6.2, React 19.3.1, Vite 7.3.8, MUI 7.3.11 고정. Docker CLI 29.1.3, Compose 5.0.1에서 MySQL 8.0.45 이미지 digest 고정.
- docker compose up -d --wait 성공. 새 볼륨에서 SHOW TABLES 빈 결과, UTC 확인. 기존 컨테이너의 3307/8080 점유로 DB 3308, 검증 시 서버 8081 사용(기본 8080 유지).
- backend에서 .\mvnw.cmd package 성공(테스트 클래스 없음). java -jar target/ec-bridge-0.0.1-SNAPSHOT.jar --server.port=8081 실행. 최초 V1 첫 DDL 오류 1253 발생. ASCII 축약을 CHARACTER SET ascii로 수정하고 업무 테이블이 없는 것을 확인한 뒤 새 DB의 실패 이력 1건만 제거했다. 재빌드 후 부팅 성공. SHOW TABLES 및 Flyway 이력, information_schema 조회로 업무·잠금 등 10개 테이블과 이력 테이블, V1 success=1, FK 8개, write_guard id=1 확인. 동일 JAR에 --spring.main.web-application-type=none 옵션으로 재기동해 검증 1건 및 재적용 없음 확인.
- frontend에서 npm.cmd ci, npm.cmd run build 성공. SERVER_PORT=8081로 npm.cmd run dev 실행 후 루트 HTTP 200, /api/t01은 Spring 404 JSON 확인(업무 API 미구현).
- T01 차단 사항 없음. Entity가 없어 JPA 매핑 검증은 T02에 진행한다. 다음 작업은 T02 Entity/Repository/fixture/mock adapter 및 제약조건·seed 재현 확인이다.

### 2026-12-26 T02 완료

- T01의 V1, 설정, 재기동 로그 및 기존 fixture를 확인했다. backend/src/main/java/com/ecbridge/persistence에 10개 Entity와 Repository를 추가했다. FK는 ID로 매핑하고 SKU·예외에 @Version, 매핑·alias·감사 등에는 @Immutable을 적용했다. source에 ProductSourceAdapter, MockProductSourceAdapter, MockController를 추가했다. backend/pom.xml에서 기존 seed-a.json과 import-b.json만 JAR에 포함한다. 원본 fixture, V1, API/DB 명세는 유지했다.
- demo/DemoSeed는 demo 프로필에서 트랜잭션 첫 조회로 write_guard 1을 잠그고 판매처 A/B와 A 상품만 생성한다. 기존 identity는 건너뛴다. 판매처 표시명은 Mock A/B로 정했다. 기본 프로필에서도 Mock 입력 조회는 가능하다.
- 기존 JAR 파일 잠금으로 backend에서 .\mvnw.cmd -o package의 repackage 실패. 기존 프로세스는 종료하지 않았다. target/t02/backend에 src와 pom.xml, target/t02/fixtures에 원본 fixture를 복사하고 .\mvnw.cmd -o -f target/t02/backend/pom.xml package 성공. 기본 경로 JAR은 잠금 해제 후 재패키징 필요.
- 루트에서 docker compose -p ecbridge-t02 run --pull never -d --no-deps -p 127.0.0.1:3318:3306 --name ecbridge-t02-mysql mysql 실행. 별도 빈 MySQL 8.0.45에서 새 JAR 기본 프로필로 V1 1회 적용 및 JPA validate 성공. backend에서 python src/test/t02.py target/t02/backend/target/ec-bridge-0.0.1-SNAPSHOT.jar 통과. 이 스크립트는 업무 데이터가 없는 전용 DB와 로컬 18318 포트가 필요하다. 검사 후 docker stop ecbridge-t02-mysql 실행, 볼륨 보존. 재실행 시 새 빈 전용 DB 필요.
- 기본 프로필 업무 9개 테이블 0건, guard 1 확인. demo 2회 기동 후 판매처 2, SKU·매핑·alias 각 1, job 등 나머지 0. 전체 업무 행 동일, A의 P000001 및 000123450001 보존. Mock 목록, A/B JSON 원본 일치 및 미등록 404 확인. UNIQUE 9종, FK 위반과 삭제 제한 대표 사례, CHECK 2종, 옵션 ID NOT NULL, 대소문자 구분, 테스트 트랜잭션 롤백 통과.
- 다음 작업은 T03 검증 planner, 매핑, apply 잠금 및 트랜잭션이다. 동시 적용 및 업무 인수 테스트는 이번 범위에 포함하지 않았다.

### 2026-12-26 기획 문서 반영 및 T03 완료

- docs/CONTEXT.md와 docs/DECISIONS.md를 원본과 동일하게 복사하고 Get-FileHash로 확인했다. 기획 당시 진행 상태는 이 작업 기록과 구분한다. README.md에 문서 역할, AGENTS.md에 세션 참조와 설계 변경 전 ADR 확인 규칙을 추가했다. 사용자 확인에 따라 ARCHITECTURE의 preview 잠금 예외를 AGENTS.md에 명시했다.
- backend/src/main/java/com/ecbridge/imports에 Planner, ImportService, ImportController를 추가했다. persistence의 ImportJob, ImportRow, Sku에 적용 및 이름 변경 메서드를 추가했다. preview는 REPEATABLE_READ, apply는 READ_COMMITTED에서 첫 조회로 guard 잠금 후 행 순서대로 Plan 레코드의 동등성을 비교한다. 로컬 소규모 데이터를 가정해 매핑과 바코드를 메모리에 읽는다. V1, API 계약, 의존성, fixture는 유지했다.
- backend에서 .\mvnw.cmd -o test 컴파일 성공(JUnit 테스트 없음). .\mvnw.cmd -o package는 기본 JAR 이름 변경 실패. T02와 동일하게 target/t03/backend에 src와 pom.xml, target/t03/fixtures에 JSON을 복사하고 .\mvnw.cmd -o -f target/t03/backend/pom.xml package 성공. 기본 JAR 재패키징 문제는 남아 있다.
- 루트에서 docker compose -p ecbridge-t03b run --pull never -d --no-deps -p 127.0.0.1:3319:3306 --name ecbridge-t03b-mysql mysql 실행 후 backend에서 python src/test/t03.py target/t03/backend/target/ec-bridge-0.0.1-SNAPSHOT.jar ecbridge-t03b-mysql 통과. 재실행은 새 Compose 프로젝트와 새 ecbridge-t03 접두사 컨테이너 이름, 빈 DB, 3319/18319 포트가 필요하다.
- 첫 DB(ecbridge-t03-mysql)에서 TC20이 B의 기존 판매처 코드와 먼저 충돌해 실패했다. 테스트를 B 최초 적용 전으로 옮겨 새 MySQL에서 TC01~08, TC14~16, TC19~20 통과. TC16은 전용 DB에 임시 CHECK를 걸어 마지막 감사 INSERT 실패를 유도하고 전체 스냅샷과 PREVIEWED 유지 확인 후 CHECK를 해제했다. docker stop으로 두 테스트 컨테이너를 정지하고 볼륨은 보존했다.
- 다음 작업은 T04 통합 식별/alias와 TC09~10이다.

### 2026-12-26 T04 완료

- backend/src/main/java/com/ecbridge/catalog의 CatalogController.java, CatalogService.java와 backend/src/test/t04.py 추가. SKU 검색·상세 및 alias 등록 구현. 검색은 매핑당 SKU 1개와 EXISTS 조건으로 중복을 방지하고 101번째 후보가 있으면 100개와 truncated=true를 반환한다. 등록은 READ_COMMITTED에서 첫 DB 작업으로 guard를 잠그고 소유자를 확인한다. 신규 등록만 ADD_BARCODE 감사 로그와 함께 커밋한다. reason은 공백 제거 후 1~500자로 처리했다.
- 루트에서 docker compose -p ecbridge-t04 run --pull never -d --no-deps -p 127.0.0.1:3320:3306 --name ecbridge-t04-mysql mysql 실행. T03처럼 backend에서 src·pom.xml을 target/t04/backend에, fixture JSON을 target/t04/fixtures에 복사한 뒤 .\mvnw.cmd -o -f target/t04/backend/pom.xml package 성공. 기본 JAR 잠금 여부는 재확인하지 않았다.
- backend에서 python src/test/t04.py target/t04/backend/target/ec-bridge-0.0.1-SNAPSHOT.jar 실행. 빈 MySQL에 Flyway 적용 및 demo 기동 후 TC09·TC10 통과. SOURCE 복수 후보, B 필터, 미등록, ANY 중복 제거, 대소문자·선행 0, 상세 조회, 잘못된 입력, 동시 및 순차 중복 등록, 다른 SKU 409, 기존 alias 보존과 감사 로그 1건 확인. docker stop ecbridge-t04-mysql 실행, 볼륨 보존. 재실행에는 새 전용 DB와 앱 포트 18320 필요.
- T04 차단 사항 없음. 100건 초과 경계는 실데이터 테스트 미실행. 다음 작업은 T05 예외 수정·재처리 및 감사 로그와 TC11~13, TC17이다.

### 2026-12-26 T05 완료

- backend/src/main/java/com/ecbridge/imports에 ExceptionController.java, ExceptionService.java 추가. ImportService.java의 상품 반영을 공유하고 Planner.java에서 숫자형 바코드 오류가 있어도 다른 필드의 충돌 검사를 유지했다. persistence/ExceptionCase.java에 시도 결과 반영 추가. backend/src/test/t05.py 추가. API·DB 명세와 V1은 유지했다.
- 수정과 재처리는 READ_COMMITTED 첫 DB 작업으로 guard 잠금. 동일 내용 수정도 version 증가. 원 배치의 다른 OPEN 행과 키·코드·바코드를 비교하며 재전송은 version 확인 전에 기존 결과를 반환한다. 해결 시 예외 상세에는 마지막 오류를 보존하고 성공 응답의 errorCode는 null이다. 감사 대상은 EXCEPTION, 재처리 correlationId는 requestId다.
- 루트에서 docker compose -p ecbridge-t05c run --pull never -d --no-deps -p 127.0.0.1:3321:3306 --name ecbridge-t05c-mysql mysql 실행. backend에서 src·pom.xml을 target/t05/backend에, fixture JSON을 target/t05/fixtures에 복사 후 .\mvnw.cmd -o -f target/t05/backend/pom.xml package 성공(JUnit 없음). python src/test/t05.py target/t05/backend/target/ec-bridge-0.0.1-SNAPSHOT.jar ecbridge-t05c-mysql 최종 통과.
- 최초 t05 통과 후 숫자형 바코드 충돌 사례 추가. t05b에서 DB 준비 전 연결 실패 후 healthy 확인 후 재실행. TC17 날짜 경계 검사에서 대상 로그가 기본 20건 밖으로 밀려 조회 크기를 100으로 수정. t05c 빈 MySQL에서 Flyway·demo 기동 후 TC11 원본·최초 적용 보존 및 SKU 생성, TC12 동시 중복 요청·해결 후 409, TC13 버전 및 OPEN 충돌, TC17 수정 전후·성공/실패·actor·correlationId·날짜·페이지·수정/삭제 불가 확인. 세 컨테이너 모두 docker stop, 볼륨 보존. 재실행은 새 프로젝트와 ecbridge-t05 접두사의 빈 전용 DB(healthy), 3321/18321 포트 필요.
- T05 차단 사항 없음. 기존 전체 회귀와 재처리 기술 실패 강제 주입은 미실행. 다음 작업은 T06 dashboard API와 5개 UI 및 TC18이다.

### 2026-12-26 T06 완료

- backend/src/main/java/com/ecbridge/dashboard/DashboardController.java, DashboardService.java 및 backend/src/test/t06.py 추가. GET /api/dashboard는 읽기 전용 REPEATABLE_READ에서 최초 적용 행, 현재 OPEN 원인·해결 수, SKU, 검증 포함 최근 5건을 집계한다. API·DB 규격과 의존성 변경 없음.
- frontend/src/main.jsx 변경, shared.jsx, operations.jsx, style.css 추가. 대시보드, 연동 검증·적용과 이력, 상품 식별과 바코드 추가, 예외 수정·재처리, 감사 로그 목록·상세를 Vite /api 프록시에 연결했다. 시각은 UTC, 매핑률 표시는 소수 둘째 자리까지다.
- 루트에서 docker compose -p ecbridge-t06 run --pull never -d --no-deps -p 127.0.0.1:3322:3306 --name ecbridge-t06-mysql mysql 실행. 기존 JAR 잠금을 피하려고 backend에서 src·pom.xml을 target/t06/backend, fixture JSON을 target/t06/fixtures에 복사 후 .\mvnw.cmd -o -f target/t06/backend/pom.xml package 성공(JUnit 없음). 최초 샌드박스 DB 연결 차단 후 권한 허용 환경에서 java -jar target/t06/backend/target/ec-bridge-0.0.1-SNAPSHOT.jar --server.port=18322 --spring.profiles.active=demo '--spring.datasource.url=jdbc:mysql://127.0.0.1:3322/ecbridge?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true' 실행. 빈 MySQL에 Flyway 및 demo 기동.
- backend에서 python src/test/t06.py 통과. TC18 초기·검증 시 0%, B 적용 및 동일 작업 재호출 후 1작업 4행 AUTO_MAP 1(25%), B3 해결 전후 OPEN 2→1, RESOLVED 0→1, SKU 3→4, 최초 지표 유지. 추가 검증 5회와 UNCHANGED·SKIP 각 1행 적용 후 최근 5건, 1/6 비율 확인. 재실행은 18322에 새 전용 DB로 기동한 demo 서버 필요.
- frontend에서 SERVER_PORT=18322 설정 후 npm.cmd run dev -- --port 15173 실행. 임시 Playwright/Chrome 검사에서 React effect가 Promise를 반환해 화면 전환 실패, 수정 후 5개 화면 통과. A 검증·적용, 복수 후보 선택과 바코드 추가, B4 수정·재처리, 감사 상세, 대시보드 재조회(1/7, 14.29%) 확인. 빈 검색·JSON 오류·상태/감사 필터 검사에서 페이지 버튼과 함께 표시되는 총건수의 테스트 선택자를 수정해 재검사 통과. 최종 npm.cmd run build 성공.
- 확인용 로컬 서버와 전용 DB는 실행 상태로 두었다. 추가 UI 테스트로 예외가 모두 해결된 상태다. T06 차단 사항 없음. 다음 T07에서 별도 빈 DB로 전체 회귀 및 시연 순서를 검증한다.

### 2026-12-26 T07 완료

- frontend/src/shared.jsx, main.jsx, operations.jsx에서 UTC로 표시하던 시각을 ARCHITECTURE 기준 Asia/Seoul(KST)로 수정했다. 감사 필터의 서울 시각은 UTC로 변환해 전송한다. API·DB 규격 변경 없음. frontend에서 npm.cmd run build 성공.
- backend에서 src와 pom.xml을 target/t07/backend에, fixtures를 target/t07/fixtures에 복사하고 .\mvnw.cmd -o -f target/t07/backend/pom.xml package 성공. JUnit 테스트는 없으며 아래 실제 MySQL 통합 테스트로 검증했다.
- 루트에서 docker compose -p <프로젝트> run --pull never -d --no-deps -p 127.0.0.1:<포트>:3306 --name <프로젝트>-mysql mysql 실행. ecbridge-t03-t07부터 ecbridge-t07-t07까지 순서대로 3319, 3320, 3321, 3324, 3323 사용. 각 새 볼륨에서 Flyway V1과 demo seed 기동. 최초 MySQL 준비 전 t03·t04·TC18·시연 서버 연결 실패 후 해당 DB healthy 및 테이블 0개 확인 후 재실행.
- backend에서 python src/test/t0N.py target/t07/backend/target/ec-bridge-0.0.1-SNAPSHOT.jar ecbridge-t0N-t07-mysql (N=3,4,5) 통과. TC01~08·14~16·19~20(동시 적용, stale, 감사 INSERT 강제 실패 전체 롤백 포함), TC09~10, TC11~13·17 확인. TC18은 기존 T06을 보존하기 위해 demo JAR을 18324→3324로 실행하고 t06.py의 18322만 메모리에서 18324로 치환해 python으로 실행, 통과.
- 별도 시연 DB 3323과 demo JAR 18323 사용. 15174 브라우저 접속 시간 초과 후 SERVER_PORT=18323으로 Vite 15175 실행. 임시 Playwright/Chrome 스크립트로 5개 화면 시연 통과. B 검증 AUTO_MAP 1, CREATE 1, REVIEW 2, SKU 1 유지. 적용 후 P000001 A/B 후보와 B 단일 상세, 동일 작업 API 재호출 결과 일치 확인. B3 바코드 000123450004로 수정 후 1회 해결, B4 INVALID_FIELD 유지. 수정·재처리 감사 상세와 KST 표시 및 시작 필터 UTC 변환 확인. 최초 1작업 4행 중 자동 매핑 1행(25%) 유지, SKU 3→4, OPEN 2→1, RESOLVED 0→1.
- 캡처 9장과 임시 검사 스크립트는 backend/target/t07에 저장(Git 제외, clean 시 삭제 가능). T07 서버 및 컨테이너만 중지, 볼륨 보존. 재실행 시 새 프로젝트명과 빈 볼륨 필요. T07 미해결 실패 없음. 다음 T08에서 README, 시연 녹화 또는 실연 및 면접 설명 준비.

### 2026-12-26 T08 완료

- README.md의 개발 전 안내를 전용 DB 준비, 빌드, demo 실행, 상태 확인, 종료와 재시연 절차로 교체했다. docs/INTERVIEW.md에 30초 소개, 3분 실연 순서, 재적용 확인 명령, 예상 질문 13개와 답변, 코드 근거를 추가했다. 사용자 요청에 따라 녹화는 제외하고 실연으로 확인했다.
- T07 원본은 그대로 두고 Copy-Item으로 PNG 9장과 DEMO.zip을 docs/demo-t07에 보관했다. Get-FileHash로 10개 파일 일치, Python zipfile로 ZIP 내부 9장 일치 확인. README와 면접 자료의 로컬 링크와 PowerShell 구문 검사 통과.
- backend에서 .\mvnw.cmd -o package는 기본 JAR 이름 변경 실패가 재현됐다. 기존 프로세스를 종료하지 않고 target/demo/backend에 src·pom.xml, target/demo/fixtures에 입력을 복사했다. .\mvnw.cmd -o -f target/demo/backend/pom.xml package 및 frontend의 npm.cmd run build 성공. 설치된 의존성을 사용해 최초 다운로드는 재검증하지 않았다.
- docker compose -p ecbridge-t08 run --pull never -d --no-deps -p 127.0.0.1:3328:3306 --name ecbridge-t08-mysql mysql 실행. healthy 확인 후 java -jar로 demo 프로필 18328, SERVER_PORT=18328로 Vite 15178 실행. Flyway 빈 스키마와 초기 SKU 1·작업 0 확인. T07 임시 스크립트의 포트를 바꿔 node check.cjs 실행, Chrome 5개 화면과 동일 작업 API 재호출 통과. 최종 1작업 4행, 자동 매핑 1행(25%), SKU 4, OPEN 1, RESOLVED 1 확인. T08 서버와 컨테이너만 정지하고 볼륨 보존.
- 기본 경로 JAR 잠금은 남아 있으며 README의 별도 빌드로 실행 가능하다. 앱 코드와 계약은 변경하지 않았다. 전체 회귀는 T07 결과를 참조한다. 계획된 작업 종료. 면접 당일에는 새 전용 DB에서 초기값을 확인하고 실연한다.

### 2026-12-26 T07 추가 대량 테스트
- 기존 src/main과 demo 빌드 소스 차이 없음 확인. docker run --pull never로 전용 mysql:8.0(3337), java -Xmx512m -jar target/demo/backend/target/ec-bridge-0.0.1-SNAPSHOT.jar로 demo(18337, 전용 DB URL 지정) 실행. 빈 DB와 demo seed 필요.
- backend에서 python -u src/test/t07_volume.py 실행. 최초 로컬 접속 권한 오류 후 권한을 받아 적재 성공. 실행 중 추가한 후속 검사 부분은 python target/volume-post.py로 별도 실행해 PASS. 재실행은 새 전용 demo에서 t07_volume.py 한 번으로 가능.
- 101행 400, 100행씩 순차 100회 CREATE 5000·AUTO_MAP 5000, 고유 SKU 10000개, 자동 매핑률 50%, 동일 작업 재적용 후 감사 10200건, 검색·필터·페이지 통과. 처음과 끝 제외 98회 HTTP 중앙값 검증 159ms, 적용 456ms. 재입력 100행 UNCHANGED, 바코드 충돌 100행 중 1행 수정 및 동일 retry 재전송 후 OPEN 99, 해결 1, seed 포함 SKU 10002, 최초 적용 10200행 유지.
- 전용 서버와 ecbridge-volume-test 중지, 볼륨 보존. 앱 변경 없음. 동시 부하·UI·검색 후보 101개 초과는 미검증. 다음 검토 대상은 전체 매핑·바코드 조회의 규모별 메모리와 잠금 대기 시간 측정.

## 첫 Codex 프롬프트
현재 저장소의 AGENTS.md와 docs/PROJECT.md, docs/REQUIREMENTS.md, docs/ARCHITECTURE.md, docs/DATABASE.md, docs/TASKS.md를 읽고 T01만 진행해. 기존 작업 파일과 설치된 Java/Maven/Node/npm/Docker 환경을 확인하고, 호환 버전을 고정해. Spring Boot 백엔드와 React/Vite 프론트엔드, MySQL Compose 및 Flyway 초기 스키마를 구성해. 기존 파일을 덮어쓰거나 다른 기능을 구현하지 말고, 부팅/DB 마이그레이션 검증 결과와 다음 작업을 보고한 뒤 TASKS.md를 갱신해.

## 이후 세션 프롬프트
AGENTS.md와 TASKS.md 및 해당 작업 명세를 먼저 읽어. 이전 작업의 변경과 테스트를 확인하고 다음 미완료 작업 하나만 구현해. 명세와 다른 선택이 필요하면 먼저 보고해. 테스트 결과와 작업 기록을 갱신해.

### T08 공개용 자료 정리
- [x] 두 프로젝트 README의 면접 준비 지시와 내부 작업용 문구 정리. interview/README.md, images 8장, github.zip, 단일 index.html 작성.
- 기존 SKU-bridge T07 캡처 4장(이전 명칭 표기)과 RunGate 임시 H2 및 Playwright 대시보드 캡처 4장 사용. Python 링크·이미지 바이트·ZIP 무결성 검사 통과. Java Playwright 오프라인 1366/390px 이미지 로드, 가로 폭, 섹션 이동, 확대 및 Esc 닫기 통과.
- 문서만 변경. 앱 회귀 및 README 빌드 절차는 재실행하지 않음. 다음 작업은 필요 시 공개 저장소에서 렌더링 확인.
- [x] T08 소개 문구 수정. 실무자 의견과 배송팀에서 본 절차를 구분하고 RunGate의 Web Running 조사 배경을 별도로 소개했다. 루트 README 및 interview/README.md, index.html, github.zip 갱신. Python으로 HTML 본문 대조, ZIP 원본 바이트 및 캡처 8장 일치 확인. 문구만 변경해 앱 테스트 생략.
- [x] T08 통합 소개에서 첫 프로젝트 이후 지원 회사의 기술을 알아보기 위해 RunGate를 기획한 동기를 반영. Python으로 README·HTML 문구 교체 및 ZIP 본문과 이미지 8장 일치 확인.

### 2026-12-27 T08 GitHub 소개
- [x] README 첫 화면에 판매처별 검색 예시와 기존 캡처 추가. Python으로 상대 링크 12개를 Git 목록과 대조하고 ZIP 9개 항목 무결성 확인. 문서 변경으로 앱 회귀는 재실행하지 않았다.
