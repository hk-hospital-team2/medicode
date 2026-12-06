# MediCode

병원 약품 품목 마스터 정합성 점검 시스템 · 한경닷컴 IT교육센터 2조 병원 팀프로젝트 (제출 2026-12-11)

> 이 프로젝트의 병원은 **"일산병원 공개 자료를 모델로 한 가상 병원"**입니다. 공개 자료의 저작권은 병원에 있어 팀 내부 학습용으로만 쓰고, 원본 파일은 저장소에 올리지 않습니다.

## 처음 오셨나요? 이 순서로 읽으세요

| 순서 | 문서 | 내용 | 걸리는 시간 |
|---|---|---|---|
| 1 | 이 README | 무엇을 만드는지, 폴더 구조, 누가 무엇을 맡는지 | 5분 |
| 2 | [DEVELOPMENT.md](DEVELOPMENT.md) | 내 PC에서 실행하기, 비밀값, DB 계정, DB 구조 바꾸는 법, 시험 | 15분 + 첫 실행 |
| 3 | [CONTRIBUTING.md](CONTRIBUTING.md) | 브랜치 → 커밋 → PR → 합치기 (Git이 처음이면 이 문서대로 따라 하기) | 10분 |
| 4 | [AGENTS.md](AGENTS.md) | 팀 공통 규칙. **AI 도구(Claude Code, Codex, Cursor 등)도 이 파일을 읽고 따릅니다** | 5분 |

## 무엇을 만드나

병원 약품 목록(입찰 내역서)과 정부 약 사전(심평원 의약품 표준코드)을 잇고, 어긋난 곳을 찾아 담당자가 처리하고 승인자가 승인하게 하는 웹 시스템입니다.

```text
① 표준코드 적재      심평원 CSV(약 31만 행)를 DB에 넣는다
② 입찰 내역서 병합    일산병원 2026 정기입찰 엑셀 2개 → 원내 품목 1,803개
③ 보험코드 자동 연결   병원 품목 ↔ 표준코드 (업체명이 다르면 '확인 필요')
④ 점검               형식 오류·허가 취소·양도양수·중복 후보를 찾는다
⑤ 처리·승인          담당자가 처리하거나 연결 변경을 제안 → 다른 사람이 승인 → 자동 재점검
⑥ 대시보드           점검 결과와 처리 현황을 숫자로 본다
+ 제조사 변경 확인, 식약처 공급중단·회수 수집
```

| 역할(화면 로그인) | 하는 일 | 시연 계정 |
|---|---|---|
| 담당자 STAFF | 점검 결과 처리, 연결 변경 제안 | `staff1` |
| 승인자 APPROVER | 제안 승인·반려 (자기 제안은 승인 불가) | `approver1` |
| 관리자 ADMIN | 데이터 적재, 감사 이력, 계정 관리 | `admin1` |

시연 계정 비밀번호는 각자 `.env` 의 `DEMO_PASSWORD` 로 정합니다. 회원가입은 없습니다(병원 내부 시스템이라 관리자가 계정을 발급, MDC-001).

## 기술 스택

| 구분 | 사용 | 버전 |
|---|---|---|
| 언어 | Java (Eclipse Temurin) | 17 — Gradle이 자동으로 받음. PC의 다른 Java와 충돌하지 않음 |
| 서버 | Spring Boot (Web MVC, Security, Batch JDBC, Validation) | 4.1.3 |
| 화면 | Thymeleaf (서버에서 HTML을 만들어 보냄. React 같은 별도 프론트 없음) | Boot 관리 |
| DB | MariaDB (Docker로 실행) | 11.8 |
| DB 접근 | MyBatis (SQL을 직접 씀) | 4.1.0 |
| DB 구조 관리 | Flyway (테이블 변경을 파일로 기록, 모두의 DB를 같게 맞춤) | Boot 관리 |
| 파일 읽기 | Apache POI (xlsx) · Commons CSV (cp949 CSV) | 5.5.1 · 1.14.1 |
| 빌드·시험 | Gradle Wrapper · JUnit 5 · Testcontainers · GitHub Actions | |

선정 근거는 슬랙 #기타 「개발환경 선정안 보완 v2」, 요구사항은 #산출물 「MediCode 요구사항 명세서」 v1.0.0 / v1.1.0 보완안을 봅니다.

## 빠르게 실행

준비물: Docker Desktop(켜 둔 상태), Git. JDK는 설치하지 않아도 됩니다.

```powershell
git clone https://github.com/hk-hospital-team2/medicode.git
cd medicode
Copy-Item .env.example .env      # 메모장으로 열어 빈칸 채우기 (DEVELOPMENT.md 2절)
.\gradlew.bat bootRun            # Git Bash/macOS: ./gradlew bootRun
```

- 앱 <http://localhost:8081> · DB `127.0.0.1:3309` (앱을 실행하면 Docker로 자동으로 뜹니다)
- 시험: `.\gradlew.bat test` (Docker로 시험용 DB를 따로 띄워서 내 DB는 건드리지 않습니다)
- 막히면 [DEVELOPMENT.md 8절 "자주 막히는 것"](DEVELOPMENT.md#8-자주-막히는-것)

## 폴더 구조

```text
medicode/
├─ AGENTS.md / CLAUDE.md        팀 공통 규칙(사람·AI 공통)
├─ DEVELOPMENT.md               실행·DB·시험 방법
├─ CONTRIBUTING.md              브랜치·커밋·PR 방법
├─ compose.yaml                 개발용 DB(MariaDB 11.8)
├─ docker/mariadb/init/         DB가 처음 만들어질 때 계정을 나누는 스크립트
├─ .env.example                 비밀값 이름 견본 (.env 는 각자 PC에만)
├─ data/                        원본 데이터 자리 (저장소에 안 올라감, data/README.md 에 받는 법)
├─ .github/                     PR·이슈 틀, 자동 빌드(workflows/ci.yml)
└─ src/
   ├─ main/java/kr/medicode/
   │  ├─ common/                보안 설정·공통 설정          (D)
   │  ├─ user/                  로그인·계정·시연 계정        (D, MDC-001·002)
   │  ├─ audit/                 감사 이력                    (D, MDC-022)
   │  └─ web/                   공통 화면·대시보드           (D, MDC-024)
   │     (기능별 패키지는 AGENTS.md 2절 표대로 담당자가 만든다)
   ├─ main/resources/
   │  ├─ application.yml        설정 (비밀값은 ${이름} 으로 .env 에서 읽음)
   │  ├─ db/migration/          테이블 구조 변경 파일(Flyway)
   │  ├─ db/seed/               내 PC 전용 연습 데이터
   │  ├─ mapper/                MyBatis SQL(XML)
   │  ├─ templates/             화면(Thymeleaf). fragments/layout.html 이 공통 틀
   │  └─ static/css/app.css     공통 스타일
   └─ test/java/kr/medicode/    자동 시험 (@MedicodeTest 하나만 붙이면 시험용 DB가 뜸)
```

## 담당

각자 맡은 기능을 **화면 + 규칙 + SQL + 시험까지 끝까지** 만듭니다("화면 담당/서버 담당"으로 나누지 않음). 이름은 팀이 정해 슬랙에 적습니다.

| 담당 | 한마디로 | Must 요구사항 |
|---|---|---|
| **A** 데이터 들여오기 | 밖의 데이터를 넣는 사람 | MDC-003 표준코드 적재, 004 판 비교, 006 업로드, 007 병합, 021 제조사 변경, 027 식약처 수집 |
| **B** 연결·점검 | 병원 약과 정부 약을 잇고 문제를 찾는 사람 | MDC-010 자동 연결, 013 형식 오류, 014 허가 취소, 015 양도양수, 016 중복 |
| **C** 처리·승인 (+PM) | 찾은 문제를 처리·승인하는 흐름을 만드는 사람 | MDC-008 품목 조회, 012 제안·승인, 020 처리·재점검 |
| **D** 공통·화면 | 바닥(로그인·권한·감사·공통 틀)을 까는 사람 | MDC-001 로그인, 002 권한, 005 검색, 022 감사, 024 대시보드, 030 화면 공통, 031 실행 환경 |
| **전원** | | MDC-028 데이터 보호, 029 정합성(코드 앞자리 0 보존) |

## 일정과 현재 상태

| 기준선 | 날짜 | 내용 |
|---|---|---|
| BL-2 중간 | 12-04 | develop: 뼈대 + 데이터 흐름 한 번 |
| BL-3 기능 동결 | 12-09 정오 | develop → main, 태그 `v1.0.0-rc` |
| BL-4 제출 | 12-11 | main 태그 `v1.0.0` |

12-06에 D가 A·B·C 몫까지 먼저 만들어 Must 흐름을 실제 데이터로 한 번 돌렸습니다(베이스라인). 무엇을·어떻게·어디까지 했는지는 [docs/베이스라인_진행정리.md](docs/베이스라인_진행정리.md)를 봅니다. 각 담당은 이 코드를 이어받아 다듬고 시험·발표를 맡습니다.

- [x] 뼈대: 로그인·로그아웃, 역할 3개, 5번 실패 시 10분 잠금, 감사 이력, 공통 화면 틀
- [x] 기반: 비밀값 `.env` 통합, DB 계정 분리(관리·앱), 감사 이력 수정·삭제 차단, Flyway 규칙, 자동 시험(Testcontainers) + GitHub Actions
- [x] A: 표준코드 적재(MDC-003)·판 비교(004) → 입찰 내역서 업로드·병합(006·007) → 제조사 변경(021)
- [ ] A: 식약처 수집(MDC-027)
- [x] B: 자동 연결(MDC-010) → 점검 규칙(013~016)
- [x] C: 품목 조회(MDC-008) → 처리·재점검(020) → 제안·승인(012)
- [x] D: 표준코드 검색(MDC-005) → 대시보드(024) → 화면 공통(030)
- [ ] 통합: 실제 데이터 통합·기능 동결(12-09), 통합테스트, 정확도 측정(MDC-025)

## 데이터

원본은 각자 `data/raw/` 에 받습니다. 이 폴더는 저장소에 올라가지 않습니다. 받는 곳과 파일 이름은 [data/README.md](data/README.md)를 봅니다.

| 데이터 | 받는 곳 |
|---|---|
| 심평원 의약품 표준코드 CSV (2024-10-14, 2025-10-31, 2026-08-31판) | 공공데이터포털 15067462 (과거 판 목록 포함) |
| 일산병원 2026 입찰 내역서, 제조사 변경·원외유지 엑셀 | 일산병원 입찰정보·원외처방 약품목록 게시판 |

## 저장소에 올리면 안 되는 것

- `.env` (DB 비밀번호·시연 비밀번호·API 키)
- `data/raw/` 의 원본 CSV·엑셀, DB 덤프
- 병원 자료에 나오는 직원 이름, 실제 환자 정보

`.gitignore` 가 막고 있지만 커밋 전에 `git status` 로 한 번 더 봅니다. 실수로 올렸다면 [CONTRIBUTING.md 7절](CONTRIBUTING.md#7-이럴-땐-이렇게)대로 합니다.

## AI 도구

팀 규칙은 [AGENTS.md](AGENTS.md) 한 곳에 있고, 도구가 자동으로 읽습니다.

| 도구 | 읽는 파일 |
|---|---|
| Codex, Cursor, GitHub Copilot, Antigravity 등 | `AGENTS.md` |
| Claude Code | `CLAUDE.md` → `AGENTS.md` 를 불러옴 |

규칙을 바꿀 때는 `AGENTS.md` 만 고칩니다(팀에 먼저 알림).
