# SKU-bridge | 상품 연동 전 검증과 예외 복구

**SKU-bridge는 여러 쇼핑몰의 상품을 등록하기 전에 코드와 바코드 충돌을 검사하는 로컬 데모입니다.** 자동으로 연결할 수 있는 상품은 바로 처리하고, 판단이 필요한 상품만 따로 수정해 재처리할 수 있습니다.

예를 들어 판매처 A와 B가 모두 상품코드 `P000001`을 사용해도 원본 코드는 그대로 유지됩니다. 상품 식별 화면에서 이 코드를 검색하면 두 후보가 나오고, 판매처 B를 선택하면 해당 상품 하나만 남습니다.

![같은 상품코드를 사용하는 두 판매처의 상품 검색 결과](docs/demo-t07/03-search.png)

캡처는 프로젝트 이름을 변경하기 전 버전입니다. [가상 상품](fixtures/import-b.json)으로 동작하며 결과는 로컬 MySQL에만 저장합니다. 실제 쇼핑몰 전송과 주문·재고·배송 처리는 지원하지 않습니다.

[동작 예시](docs/DEMO.md) · [오프라인 캡처 9장](docs/demo-t07/DEMO.zip)

## Windows PowerShell에서 실행

각 터미널은 저장소 루트에서 시작한다. Docker Desktop, JDK 17, Node 24.13.0, npm 11.6.2를 사용했다. Spring Boot 3.5.16과 Maven Wrapper, MySQL 8.0.45, React 19와 Vite 7을 사용한다. 최초 설치에는 의존성과 이미지 다운로드가 필요할 수 있다.

### 1. 독립된 MySQL 환경 구성

빈 DB로 시작하려면 사용한 적 없는 Compose 프로젝트 이름을 지정한다. 기존 볼륨의 `.env`는 유지한다. 새 환경에서만 로컬 암호를 생성하고 파일은 공유하지 않는다.

```powershell
if (!(Test-Path .env) -or !(Select-String -Quiet -Path .env -Pattern "^SKU_DB_PASSWORD=")) {
    'SKU_DB_PASSWORD=' + [guid]::NewGuid().ToString('N') | Add-Content .env -Encoding ascii
}
$demo = 'skubridge-demo-01'
docker compose -p $demo run -d --no-deps -p 127.0.0.1:3328:3306 --name "$demo-mysql" mysql
docker inspect -f '{{.State.Health.Status}}' "$demo-mysql"
```

마지막 명령을 반복해 `healthy`를 확인한다. 이미지가 준비된 환경에서는 `run` 뒤에 `--pull never`를 추가할 수 있다. 같은 데이터를 이어서 보려면 생성 명령 대신 `docker start "$demo-mysql"`을 쓴다.

### 2. 백엔드 빌드 및 실행

저장소 루트에서 다음 명령을 실행한다. Windows에서 기존 JAR이 잠겨 있으면 해당 앱을 종료한 뒤 다시 빌드한다.

```powershell
Set-Location backend
.\mvnw.cmd package
```

`BUILD SUCCESS` 확인 후 `backend`에서 실행한다. 루트에서 시작한다면 먼저 `Set-Location backend`를 실행한다. `demo` 프로필이 판매처 A/B와 A 상품 한 건을 준비한다. 재시작해도 기존 적용 내역은 유지된다.

```powershell
java -jar target/sku-bridge-0.0.1-SNAPSHOT.jar --server.port=18328 --spring.profiles.active=demo '--spring.datasource.url=jdbc:mysql://127.0.0.1:3328/skubridge?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true'
```

### 3. 프론트엔드 실행

두 번째 터미널에서 실행한다. 첫 설치 또는 lockfile 변경 시 `frontend`에서 `npm.cmd ci`를 먼저 실행한다.

```powershell
Set-Location frontend
if (!(Test-Path node_modules)) { npm.cmd ci }
$env:SERVER_PORT='18328'
npm.cmd run dev -- --port 15178
```

[대시보드](http://127.0.0.1:15178)와 [프록시를 거친 API](http://127.0.0.1:15178/api/dashboard)를 연다. 빈 DB에서 시작하면 등록 SKU 1, 적용 작업 0, 미해결 예외 0이다. API 시각은 UTC, 화면은 KST다.

| 단계                                                         | 확인할 결과                                                                  |
| ------------------------------------------------------------ | ---------------------------------------------------------------------------- |
| 연동 검증·적용 → Mock B 불러오기 → 사전 검증              | AUTO_MAP 1, CREATE 1, REVIEW 2. SKU 1 유지                                   |
| 검증 결과 적용 → 상품 식별 → P000001                       | A/B 후보 2개. 판매처 B로 좁히면 1개                                          |
| 예외 관리 → B3 바코드 정정 → 수정 저장 → 저장된 값 재처리 | `000123450004`로 정정하고 사유 기록. B4는 미해결 유지                      |
| 감사 로그 → 대시보드                                        | 수정 전후와 재처리 기록, SKU 4, 미해결 1, 해결 1, 최초 자동 매핑률 1/4 = 25% |

### 4. 종료와 문제 해결

두 서버는 각 터미널에서 Ctrl+C로 종료한다. 첫 터미널에서 `docker stop "$demo-mysql"`로 전용 DB만 정지한다. 다시 빈 DB가 필요하면 다른 프로젝트 이름으로 1단계부터 시작한다.

- DB 연결 실패 시 컨테이너 상태, `.env` 위치, JDBC 포트를 확인한다. 3328을 바꾸면 Docker 포트와 JDBC URL을 함께 바꾼다.
- 화면에서 API 연결이 실패하면 백엔드의 `--server.port`와 Vite의 `SERVER_PORT`가 같은지 확인하고 Vite를 다시 시작한다.
- `STALE_PREVIEW` 발생 시 최신 데이터로 다시 검증한다.

## 검증과 설계 자료

새 MySQL 볼륨과 Flyway로 TC01~20 및 Chrome 5개 화면을 검증했다. Maven 빌드만으로 인수 테스트가 실행되지는 않는다. [테스트 조건](docs/TEST_CASES.md)과 [작업 기록](docs/TASKS.md)의 전용 DB 및 Python 실행 절차를 참고한다. 기존 DB에서 강제 롤백 테스트를 실행하지 않는다.

[범위](docs/PROJECT.md) · [결정 근거](docs/DECISIONS.md) · [요구사항](docs/REQUIREMENTS.md) · [구조](docs/ARCHITECTURE.md) · [DB](docs/DATABASE.md) · [API](docs/API_SPEC.md)
