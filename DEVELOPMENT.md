# MediCode 개발 규칙 (DEVELOPMENT)

팀원 모두가 같은 방법으로 실행하고, DB를 같은 규칙으로 바꾸기 위한 문서다. 처음 받으면 1절부터 순서대로 한 번 따라 한다.
브랜치·커밋·PR 규칙은 [CONTRIBUTING.md](CONTRIBUTING.md)를 본다.

## 1. 처음 한 번 실행하기

준비물: **Docker Desktop**(켜 둔 상태), Git, IntelliJ IDEA(선택). JDK는 설치하지 않아도 된다. Gradle이 Java 17을 자기 폴더(`~/.gradle/jdks`)에 받아서 쓰고, PC에 있는 다른 Java와 다른 프로젝트는 건드리지 않는다.

```powershell
git clone https://github.com/hk-hospital-team2/medicode.git
cd medicode
Copy-Item .env.example .env      # Git Bash/macOS: cp .env.example .env
notepad .env                     # 빈칸 채우기(2절)
.\gradlew.bat bootRun            # Git Bash/macOS: ./gradlew bootRun
```

- 처음 실행은 Java 17·라이브러리·DB 이미지를 받느라 몇 분 걸린다.
- 앱: <http://localhost:8081> · DB: `127.0.0.1:3309` (앱을 실행하면 Docker로 DB가 자동으로 뜬다)
- **반드시 프로젝트 폴더(`medicode`)에서 실행한다.** 다른 폴더에서 실행하면 `.env` 를 못 찾아 "Could not resolve placeholder 'DB_APP_PASSWORD'" 오류가 난다. IntelliJ 실행 설정의 Working directory도 프로젝트 폴더로 둔다.

## 2. 비밀값은 `.env` 한 곳에만

| 이름 | 무엇 | 정하는 법 |
|---|---|---|
| `DB_ROOT_PASSWORD` | DB 최고 관리자 비밀번호 | 각자 아무 값(영문·숫자 12자 이상) |
| `DB_ADMIN_PASSWORD` | 관리 계정 `medicode_admin` 비밀번호 | 각자 아무 값 |
| `DB_APP_PASSWORD` | 앱 계정 `medicode_app` 비밀번호 | 각자 아무 값 |
| `DEMO_PASSWORD` | 시연 계정 3개 공통 비밀번호 | 각자 아무 값. 비우면 시연 계정을 만들지 않는다 |
| `PUBLIC_API_KEY` | 공공데이터포털 인증 키 | 각자 발급. 없으면 비워 둔다 |

- Docker(`compose.yaml`)와 Spring Boot(`application.yml`)가 **둘 다 이 파일 하나**를 읽는다. 다른 곳에 비밀번호를 적지 않는다.
- 팀원끼리 값이 같을 필요 없다. 각자 PC의 DB는 각자 것이다.
- `.env` 는 저장소에 올라가지 않는다. 슬랙·이슈·PR·커밋 메시지에도 적지 않는다.
- DB 비밀번호 3개는 **DB가 처음 만들어질 때만** 쓰인다. 나중에 바꾸면 4절대로 DB를 새로 만든다.

## 3. 계정

### 화면 로그인 계정(시연 계정)

| 아이디 | 역할 | 할 수 있는 일 |
|---|---|---|
| `staff1` | 담당자(STAFF) | 점검 결과 처리, 연결 변경 제안 |
| `approver1` | 승인자(APPROVER) | 담당자 제안 승인·반려 (자기가 낸 제안은 승인 불가) |
| `admin1` | 관리자(ADMIN) | 데이터 적재, 감사 이력, 계정 관리 |

- 아이디는 고정(`application.yml`), 비밀번호는 각자 `.env` 의 `DEMO_PASSWORD`.
- 앱이 뜰 때 없으면 만든다. 이미 있으면 건드리지 않는다(비밀번호를 바꿔도 기존 계정은 그대로 → 4절로 DB를 새로 만든다).
- **회원가입 화면은 없다.** 병원 내부 시스템이라 계정은 관리자가 발급한다(요구사항 MDC-001). 관리자 계정 관리 화면은 선택 기능이다.
- 비밀번호 5번 틀리면 10분 잠긴다. 로그인 성공·실패는 감사 이력에 남는다.

### DB 계정(2개로 나눠 씀)

| 계정 | 누가 쓰나 | 할 수 있는 일 |
|---|---|---|
| `medicode_admin` | Flyway(앱 시작 시 마이그레이션) | 테이블 생성·변경·삭제 |
| `medicode_app` | 앱이 평소에 | 데이터 읽기·추가·수정·삭제만. 테이블 생성·삭제·비우기(TRUNCATE) 불가 |

- 앱 코드에 버그가 있어도 테이블을 지우거나 구조를 바꿀 수 없게 하려는 것이다(실무에서 흔히 쓰는 최소 권한 방식).
- **감사 이력(`audit_log`)은 추가만 된다.** 수정·삭제는 어느 계정이든 DB 트리거가 오류로 거절한다. 감사 이력을 고치는 코드를 만들지 않는다.
- DB 도구(IntelliJ Database, DBeaver)로 볼 때: `127.0.0.1:3309`, DB `medicode`, 보통은 `medicode_app` 으로 접속한다.

## 4. DB를 새로 만들기(초기화)

```powershell
docker compose down -v     # DB 컨테이너와 데이터(볼륨)를 지운다
.\gradlew.bat bootRun      # 다시 실행하면 빈 DB가 새로 만들어지고 마이그레이션이 처음부터 적용된다
```

이럴 때 한다.

- `.env` 의 DB 비밀번호나 `DEMO_PASSWORD` 를 바꿨을 때
- `docker/mariadb/init/` 안의 파일이 바뀐 커밋을 받았을 때(이 폴더는 DB가 처음 만들어질 때만 실행된다)
- 아직 합치지 않은 내 마이그레이션을 고치고 싶을 때(5절)
- 실행할 때 Flyway 오류(validate failed, checksum mismatch)가 날 때

내 PC DB의 데이터만 지워진다. 원본 파일(`data/raw/`)과 코드는 그대로다.

## 5. DB 구조 바꾸기(Flyway 마이그레이션) 규칙

테이블을 만들거나 바꾸는 SQL은 **반드시** `src/main/resources/db/migration/` 에 파일로 추가한다. DB 도구에서 직접 `CREATE`·`ALTER` 하지 않는다(내 PC에만 생기고 팀원 DB와 달라진다).

### 파일 이름

```text
V{날짜_시각}__{설명}.sql        밑줄: 날짜와 시각 사이 1개, 설명 앞 2개

V20261203_1430__create_std_code.sql
V20261204_0915__add_item_maker_name.sql
```

- 날짜·시각은 **파일을 만든 지금 시각**으로 쓴다. 4명이 동시에 만들어도 번호가 겹치지 않는다(1, 2, 3 번호는 서로 겹친다).
- 설명은 영어 소문자와 밑줄로 짧게.
- 파일 하나에는 한 가지 변경만. 한글 주석으로 무엇을·왜(요구사항 번호)를 적는다.

### 지켜야 할 것

1. **develop에 합쳐진 마이그레이션 파일은 절대 고치지 않는다.** 이미 팀원 DB에 적용됐기 때문에 고치면 모두의 앱이 "checksum mismatch"로 안 뜬다. 바꾸려면 **새 파일**을 추가한다(예: `ALTER TABLE ...`).
2. 아직 내 브랜치에만 있는 파일은 고쳐도 된다. 고친 뒤 4절대로 내 DB를 새로 만든다.
3. 되돌리기(rollback) 파일은 없다. 잘못 만든 것도 새 파일로 고친다.
4. 테이블·컬럼 이름은 영어 소문자와 밑줄(`std_code`, `maker_name`). 문자 집합은 `utf8mb4`.
5. 내 PC(local)에서는 날짜가 앞선 팀원 파일이 늦게 합쳐져도 적용된다(out-of-order). 자동 시험·CI는 순서를 엄격히 보므로, 합치기 전 develop을 받아 시험을 한 번 돌린다.
6. 1번과 "버전 번호 겹침"은 GitHub Actions(`migration-guard`)가 **어느 브랜치든 push 할 때마다** 검사한다. 빨간 X가 뜨면 결과 화면 안내대로 고친다.

> 기반 파일 2개(`V20261202_0900__core_user_audit.sql`, `V20261202_0910__spring_batch_schema.sql`)도 같은 규칙을 따른다. Spring Batch 기록 테이블도 앱 계정이 만들 수 없어서 Flyway가 만든다.

## 6. 연습 데이터(seed)

- 화면을 만들며 확인할 가짜 데이터는 `src/main/resources/db/seed/R__local_기능.sql` 에 둔다.
- **내 PC(local)에서만** 적용된다. 자동 시험·CI에는 들어가지 않는다.
- `R__` 파일은 내용이 바뀔 때마다 다시 실행되므로, 여러 번 실행돼도 같은 결과가 되게 쓴다(`INSERT IGNORE` 등).
- 실제 병원 자료·직원 이름·심평원 원본은 넣지 않는다(저장소에 올라간다). 실제 자료는 화면의 적재 기능으로 넣는다.

## 7. 자동 시험

```powershell
.\gradlew.bat test         # Docker Desktop이 켜져 있어야 한다
```

- 시험할 때마다 **새 MariaDB 11.8 컨테이너**를 띄우고 끝나면 지운다. 내 PC의 DB(3309)는 건드리지 않고 `.env` 도 필요 없다.
- 통합 시험 클래스에는 `@MedicodeTest` 하나만 붙인다. 모든 시험이 컨테이너 1개를 함께 쓴다.

```java
@MedicodeTest
class StdCodeLoadTests {
    @Autowired JdbcTemplate jdbc;   // MockMvc 로 화면 요청 시험도 가능
    @Test void loadsCsv() { ... }
}
```

- 시험끼리 같은 DB를 쓰므로, 다른 시험이 넣은 데이터에 기대지 않게 쓴다(내가 넣은 데이터로만 확인).
- `TestMedicodeApplication` 의 main 을 실행하면 `.env` 없이 임시 DB로 앱을 띄울 수 있다(끄면 데이터 사라짐, 시연 비밀번호는 `test-only-password`).
- PR을 올리면 GitHub Actions(`.github/workflows/ci.yml`)가 같은 시험을 GitHub 서버에서 돌린다. **빨간 X가 뜨면 원인을 확인하고, 모르겠으면 슬랙에 "CI 실패, 확인 부탁"을 남긴다.**

지금 있는 시험: 앱 시작·마이그레이션 적용, 시연 계정 생성, 로그인 성공·실패 기록, 비로그인 차단, 담당자의 관리자 화면 접근 차단, 감사 이력 수정·삭제 차단.

## 8. 자주 막히는 것

| 증상 | 원인과 해결 |
|---|---|
| `Could not resolve placeholder 'DB_APP_PASSWORD'` | `.env` 가 없거나 프로젝트 폴더 밖에서 실행했다. 1절 확인 |
| `.env 에 DB_..._PASSWORD 를 채우세요` (Docker 오류) | `.env` 의 해당 칸이 비었다 |
| `Access denied for user 'medicode_app'` | `.env` 비밀번호를 DB를 만든 뒤에 바꿨다 → 4절 |
| `Validate failed` / `checksum mismatch` | 합쳐진 마이그레이션 파일을 고쳤다 → 되돌리고 새 파일로. 내 PC만 꼬였으면 4절 |
| `Cannot connect to the Docker daemon` / 시험이 `Could not find a valid Docker environment` | Docker Desktop을 켠다 |
| 포트 3309 또는 8081 사용 중 | 다른 프로그램이 쓰고 있다. `netstat -ano \| findstr :3309` 로 찾아 끈다 |
| `/docker-entrypoint-initdb.d/01-app-user.sh: bad interpreter` | 줄바꿈이 CRLF로 바뀌었다. `.gitattributes` 가 막지만, 직접 고쳤다면 LF로 저장 후 4절 |
| 시연 계정 로그인 실패 | `.env` 의 `DEMO_PASSWORD` 확인. 바꿨다면 4절. 5번 틀리면 10분 잠김 |

## 9. 저장소에 올리면 안 되는 것

- `.env` (비밀번호·API 키)
- `data/raw/` 의 원본 CSV·엑셀, DB 덤프
- 병원 자료에 나오는 직원 이름

`.gitignore` 가 막고 있지만, 커밋 전에 `git status` 로 한 번 더 본다.
