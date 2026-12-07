# AGENTS.md — 팀 공통 규칙

사람과 AI 도구(Claude Code, Codex, Cursor, GitHub Copilot, Antigravity 등) 모두 이 문서를 따릅니다.
**AI 도구는 작업 전에 이 문서와 [DEVELOPMENT.md](DEVELOPMENT.md)를 읽습니다.**

규칙은 두 종류입니다.

- **꼭 지킬 것(3절):** 어기면 팀 전체가 깨지거나 사고가 나는 것만 모았습니다. 애매하면 멈추고 사람(팀)에게 묻습니다.
- **권장(4~7절):** 기본 방향입니다. 상황에 맞게 판단해도 됩니다.

## 1. 프로젝트

- 이름: **MediCode** — 병원 약품 품목 마스터 정합성 점검 시스템. 한경닷컴 IT교육센터 2조 병원 팀프로젝트(4명, 제출 2026-12-11)
- 병원: **"일산병원 공개 자료를 모델로 한 가상 병원"**. 화면·문서·코드 주석·시험 데이터 어디서나 이렇게 부르고 병원 로고를 쓰지 않는다(MDC-028)
- 요구사항 정본: 「MediCode 요구사항 명세서」 v1.0.0 + v1.1.0 보완안(MDC-001~031). 번호는 문서에 있는 것만 쓴다
- 기술: Java 17, Spring Boot 4.1.3, Thymeleaf, MyBatis 4.1.0, MariaDB(로컬 12.3 · 3300 포트, 또는 compose.yaml의 11.8), Flyway, Spring Batch, Apache POI, Commons CSV, Gradle, JUnit 5. JPA·React·Lombok은 쓰지 않는다
- 역할(화면 로그인): 담당자 `STAFF`, 승인자 `APPROVER`, 관리자 `ADMIN`. 제안한 사람은 자기 제안을 승인할 수 없다(MDC-002)

## 2. 코드 위치와 담당

기능별로 패키지를 나눈다(`com.medicode.<기능>`, 이 브랜치 `andykim/medicode` 기준. 팀 통합본 develop은 `kr.medicode`). 화면 컨트롤러는 `web` 에 모으고, 업무 규칙은 기능 패키지의 Service 에 둔다. 아래 표에 없는 패키지가 필요하면 팀에 알리고 이 표에 더한다.

| 패키지 | 팀 담당 | 요구사항 |
|---|---|---|
| `common` | D | 공통 예외, 문자열·코드 정리(`Texts`: 9자리 코드, 업체명 비교 I-19) |
| `auth` | D | MDC-001 로그인·5회 실패 잠금, 002 권한·보안 설정, 시연 계정 만들기 |
| `audit` | D | MDC-022 감사 이력 (접속 IP 포함) |
| `web` | D | 모든 화면 컨트롤러, MDC-024 대시보드, 023 CSV, 404·403 안내 |
| `stdcode` | A | MDC-003 표준코드 적재, 004 판 비교, 005 검색 |
| `bid` | A | MDC-006 입찰 내역서 읽기·업로드, 007 병합, 009 연도별 비교 |
| `job` · `sample` | A | Spring Batch 작업(표준코드 적재·식약처 수집·샘플 일괄 적재), 매일 06시 예약 |
| `maker` · `mfds` | A | MDC-021 제조사 변경, 027 식약처 공급중단·회수 |
| `pay` | A | MDC-026 급여 여부 조회 (심평원 약가기준정보 API) |
| `check` | B | MDC-010 자동 연결, 013~019 점검 규칙, 015 후속 코드, 020 재점검, 008 품목 조회 |
| `link` | B | MDC-011 미연결 후보 제시 |
| `demo` | B | MDC-025 정확도 측정, CHK-002·010 가상 품목 시연 |
| `approval` | C | MDC-012 연결 변경 제안·승인, 현재 연결 반영 |

| 종류 | 위치 |
|---|---|
| 화면 | `src/main/resources/templates/*.html` (공통 틀 `fragments/layout.html`, 품목 상세 `fragments/item.html`) |
| SQL | 짧으면 Mapper 인터페이스의 `@Select` 등, 길거나 동적이면 `src/main/resources/mappers/*.xml` |
| 테이블 변경 | `src/main/resources/db/migration/` (V1~V7, [docs/데이터베이스_구조.md](docs/데이터베이스_구조.md)) |
| 시험 | `src/test/java/com/medicode/` (DB 없이 도는 규칙 단위 시험) |

## 3. 꼭 지킬 것

1. **`main`·`develop` 에 직접 커밋·푸시하지 않는다.** `feature/` 브랜치에서 작업하고 PR로 합친다(CONTRIBUTING.md).
2. **비밀값을 올리지 않는다.** `application-local.yml`(DB 비밀번호, 시연 비밀번호, 공공데이터포털 키)을 커밋·코드·로그·PR·이슈·슬랙에 쓰지 않는다. 새 비밀값이 생기면 `application-local.example.yml` 에 **이름과 자리표시 값만** 더하고, `application.yml` 에는 빈 기본값(`${이름:}`)만 둔다.
3. **원본 데이터를 올리지 않는다.** 심평원 CSV, 일산병원 엑셀, API 응답 원문, DB 덤프는 `data/` 에만 둔다(`data/README.md` 말고는 자동으로 커밋에서 빠짐). 병원 자료의 직원 이름, 실제 환자 정보는 어디에도 쓰지 않는다.
4. **DB 구조는 새 마이그레이션 파일로만 바꾼다.** develop에 합쳐진 `db/migration/` 파일은 절대 고치지 않는다. DB 도구에서 직접 `CREATE`·`ALTER` 하지 않는다.
5. **감사 이력(`audit_log`)은 추가만 한다.** 기록은 `AuditService` 로만 하고, 수정·삭제 코드를 만들지 않는다(DB가 막는다).
6. **공용 파일은 팀에 알리고 고친다.** 다른 사람 담당 패키지와 아래 파일은 고치기 전에 슬랙에 알린다.
   - `build.gradle`, `settings.gradle`, `application.yml`, `compose.yaml`, `docker/`, `.github/`
   - `common` 패키지, `templates/fragments/layout.html`, `static/css/app.css`
   - `AGENTS.md`, `DEVELOPMENT.md`, `CONTRIBUTING.md`
7. **AI 도구는 사람의 확인 없이 커밋·푸시하거나 PR을 합치지 않는다.** 올라갈 파일 목록과 내용을 사람에게 먼저 보여 준다.

## 4. 데이터 약속 (권장, 바꾸려면 팀에서 정하고 이 문서를 고친다)

- 인코딩 UTF-8, DB `utf8mb4`, 시간대 Asia/Seoul. 심평원 표준코드 CSV만 **cp949** 로 읽는다
- **코드는 모두 문자열**로 다룬다. 앞자리 0을 지키고 숫자로 바꾸지 않는다(MDC-029)
  - 표준코드 13자리, 제품코드(보험코드) 9자리(8자리면 앞에 0), 원내코드는 병원 원본 그대로
- 결과에는 기준이 된 표준코드 판의 기준일을 함께 저장한다(MDC-029)
- DB 테이블·컬럼 `snake_case`(예: `std_code`, `maker_name`), Java `camelCase`. MyBatis가 자동으로 바꿔 준다
- 날짜·시각은 `LocalDate`·`LocalDateTime`, DB는 `DATE`·`DATETIME`
- 업체명 비교는 팀 이슈 I-19 규칙으로 한다: (주)·㈜·주식회사·(유)·공백·마침표·쉼표·붙임표를 지우고, 한쪽 이름이 다른 쪽을 포함하면 같은 업체(MDC-010, `Texts.sameCompany`)
- 가상(시연용) 데이터는 화면에 "시연용 데이터"로 표시한다(MDC-028)

## 5. 코드 작성 방식 (권장)

- 흐름: `Controller`(화면·요청) → `Service`(업무 규칙, `@Transactional`) → `Mapper`(SQL). Controller에서 Mapper를 바로 부르지 않는다
- DB에서 읽은 행과 화면 입력은 Java `record` 로 받는다. 입력은 `@Valid` 로 검사한다
- 권한: URL 규칙은 `common/SecurityConfig`, 기능 단위는 `@PreAuthorize("hasRole('APPROVER')")`. 화면에서 버튼을 숨기는 것만으로 막았다고 보지 않는다
- 폼은 `th:action` 을 써서 CSRF 토큰이 자동으로 들어가게 한다
- 중요한 동작(적재, 제안, 승인·반려, 처리, 권한 거부)은 `AuditService.record(...)` 로 남긴다
- 대량 적재(표준코드 31만 행 등)는 Spring Batch Job으로 만들고 한 번에 다 메모리에 올리지 않는다
- 화면은 공통 틀(왼쪽 메뉴 · 가운데 목록 · 오른쪽 상세)과 `app.css` 의 색·태그를 쓴다(MDC-030)
- 숫자·건수를 주석·문서·화면에 적을 때는 SQL로 실제로 센 값만 쓴다

## 6. 시험 (권장)

- 규칙 단위 시험은 DB 없이 돌게 만든다(`RulesTest`, `CandidateServiceTest`, `PayParseTest` 등). 화면·DB까지 이어진 확인은 [docs/테스트_가이드.md](docs/테스트_가이드.md)의 T-01~T-18 순서로 한다
- 요구사항의 "완료 확인 방법"을 시험으로 옮긴다. 예: MDC-003 "같은 판을 두 번 넣어도 중복 없음"
- 시험 데이터는 직접 만든 작은 가짜 데이터만 쓴다. 실제 원본 파일을 시험에 넣지 않는다
- PR 전에 `./gradlew test` 를 돌린다. GitHub Actions가 실패(빨간 X)하면 원인을 확인하고, 모르겠으면 슬랙에 "CI 실패, 확인 부탁"을 남긴다

## 7. AI 도구 작업 방식 (권장)

- `.editorconfig` 를 따른다. 요청과 관련 없는 파일을 대량으로 고치거나 줄바꿈·들여쓰기만 바꾸지 않는다
- **확실하지 않은 것은 지어내지 않는다.** 라이브러리 버전·API 이름, 테이블·컬럼 이름, 요구사항 번호, 공공 API 응답 형식은 코드·문서·공식 문서에서 확인하고, 없으면 사람에게 묻는다
- 빌드 설정(`build.gradle`), 공통 설정, 다른 사람 담당 패키지를 바꿔야 하면 먼저 사람에게 확인한다
- `application-local.yml` 내용, 키, 비밀번호를 AI 대화창에 붙여 넣지 않는다. 원본 데이터는 열 이름과 몇 줄만 보여 주고 파일 전체를 올리지 않는다
- 작업이 끝나면 무엇을 바꿨는지, 무엇을 돌려 봤는지(시험 결과), 확인 못 한 것이 무엇인지 말한다
- AI가 만든 코드도 올리는 사람이 읽고, 돌려 보고, 무슨 일을 하는지 설명할 수 있어야 한다. 커밋·PR은 본인 GitHub 계정으로 하고, PR 점검표에 쓴 도구를 적는다
- 사용자가 Git 사용법(브랜치, 커밋, 푸시, PR, 충돌)을 물으면 CONTRIBUTING.md를 기준으로 안내한다
