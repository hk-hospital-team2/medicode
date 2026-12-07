# MediCode — 김형준(andykim) 구현본

병원 약품 품목 마스터 정합성 점검 시스템 — 일산병원 공개 입찰자료 + 심평원 의약품 표준코드 대조

> 이 프로젝트의 병원은 **"일산병원 공개 자료를 모델로 한 가상 병원"**입니다. 공개 자료의 저작권은 병원에 있어 팀 내부 학습용으로만 쓰고, 원본 파일은 저장소에 올리지 않습니다.

이 브랜치(`andykim/medicode`)는 팀 통합본(develop, `kr.medicode`)과 **따로 돌아가는 개인 구현본**입니다. 팀 규칙 문서(AGENTS·CONTRIBUTING)와 산출물은 그대로 두고, 코드와 실행 문서만 이 구현본으로 바꿨습니다.

## 처음 오셨나요? 이 순서로 읽으세요

| 순서 | 문서 | 내용 |
| --- | --- | --- |
| 1 | 이 README | 무엇을 만들었는지, 폴더 구조, 시연 계정, API 키 |
| 2 | [DEVELOPMENT.md](DEVELOPMENT.md) | 내 PC에서 실행하기, DB 계정, 점검 규칙 설명 |
| 3 | [docs/테스트_가이드.md](docs/테스트_가이드.md) | 기능별 시험 순서와 기대값 (T-01~T-18) |
| 4 | [docs/데이터베이스_구조.md](docs/데이터베이스_구조.md) | 테이블 구조, Flyway 파일 |
| 5 | [CONTRIBUTING.md](CONTRIBUTING.md) · [AGENTS.md](AGENTS.md) | 브랜치·커밋·PR 방법, 팀 공통 규칙 (AI 도구도 이 규칙을 따름) |

## 팀 통합본(develop)과 다른 점

| 구분 | 팀 통합본 | 이 구현본 |
| --- | --- | --- |
| 패키지 | `kr.medicode` | `com.medicode` |
| 위치 | develop 브랜치 | `andykim/medicode` 브랜치 (같은 폴더 구조: `build.gradle`, `src/`) |
| 앱 주소 | http://localhost:8081 | http://localhost:8080 |
| DB | Docker MariaDB 11.8 · 3309 포트 | 로컬 MariaDB · 3300 포트 (없으면 `compose.yaml`) |
| 비밀값 | `.env` | `src/main/resources/application-local.yml` (Git 제외) |
| 시연 계정 | `staff1` · `approver1` · `admin1` | `master` · `approver` · `admin` |
| 업체명 비교 | (주)·㈜·주식회사·(유)·공백·마침표 | 팀 이슈 I-19 규칙 (붙임표·쉼표도 지우고 포함 관계면 같은 업체) |

1,803개(2026 정기·퇴장방지) 기준 결과는 정답표와 같습니다: 업체명 일치 137 · 다름 12 · 비교 불가 14, CHK-003 7(공고 전 6), CHK-004 31(우선 검토 15 · 전환 중 14 · 공고 후 2).

## 폴더 구조

```text
medicode/
├─ README.md · DEVELOPMENT.md   소개 · 실행 방법
├─ AGENTS.md · CLAUDE.md · CONTRIBUTING.md   팀 공통 규칙 · 브랜치·커밋·PR 방법
├─ build.gradle · settings.gradle · gradlew.bat   Spring Boot 4.1.3 (Gradle 9.9.3 Wrapper, Java Toolchain 17)
├─ src/main/
│     ├─ java/com/medicode/
│     │  ├─ auth/      로그인 · 역할 · 로그인 실패 제한 · 시연 계정
│     │  ├─ stdcode/   심평원 표준코드 적재(CSV cp949) · 버전 비교 · 검색
│     │  ├─ bid/       일산병원 입찰 내역서 읽기(정기형·수시형) · 공고 병합
│     │  ├─ check/     코드 연결 · 점검 규칙(CHK-001~012) · 후속 코드 · 재점검
│     │  ├─ approval/  연결 변경 제안 · 승인/반려 · 현재 연결 반영
│     │  ├─ maker/     제조사 변경 안내 대조
│     │  ├─ mfds/      식약처 공급중단·회수 매일 수집 · 원내 품목 대조
│     │  ├─ link/      미연결 품목 후보 제시 (성분명·규격 점수)
│     │  ├─ pay/       급여 여부 조회 (심평원 약가기준정보 API, 품목 하나씩)
│     │  ├─ sample/    샘플 일괄 적재 (data 폴더)
│     │  ├─ job/       Spring Batch 작업(표준코드 적재·비교 · 식약처 수집 · 샘플 적재) · 매일 수집 예약
│     │  ├─ audit/     감사 이력 (DB 권한으로 수정·삭제 차단)
│     │  └─ web/       화면 컨트롤러 · CSV 내보내기
│     └─ resources/
│        ├─ application.yml · application-local.example.yml
│        ├─ db/migration/V1~V7          (Flyway: 업무 테이블 · Spring Batch · 앱 계정 권한 · 식약처 · 감사 IP · 시연 품목 · 날짜 통일)
│        ├─ mappers/*.xml               (MyBatis)
│        └─ templates/ · static/        (Thymeleaf 화면 · CSS · JS)
├─ docs/               테스트 가이드 · DB 구조 · 아키텍처 그림 · 팀 산출물(산출물/)
├─ run/backend.ps1     백엔드 실행 스크립트
├─ data/               샘플 자료 (Git 제외, 팀 내부용)
├─ .github/            팀 PR·이슈 틀, 자동 빌드(workflows/ci.yml)
└─ compose.yaml        MariaDB가 없는 팀원용 DB 컨테이너
```

## 빠른 실행

1. MariaDB(이 PC는 **3300 포트**)가 켜져 있는지 확인합니다. DB `medicode`와 테이블은 처음 실행 때 자동으로 만들어집니다.
2. `src/main/resources/application-local.example.yml`을 `application-local.yml`로 복사해 값을 넣습니다.
   - 관리 계정(`spring.flyway.user/password`): 테이블을 만드는 계정. 이 PC는 금융프로젝트와 같은 root 계정으로 넣어 두었습니다.
   - 앱 계정(`spring.datasource.username/password`, `medicode_app`): 처음 실행 때 Flyway V3가 만들고, 감사 이력은 조회·추가만 하도록 권한을 줍니다.
3. 실행: `powershell -ExecutionPolicy Bypass -File run\backend.ps1` (= `.\gradlew.bat bootRun`) → http://localhost:8080
   - JDK 17이 없으면 Gradle이 Eclipse Temurin 17을 자동으로 받아 씁니다 (Java Toolchain).
4. 관리자 계정으로 로그인 → **자료 → 공고 적재 → 샘플 일괄 적재** (몇 분 걸림)

### 시연 계정 (처음 실행 때 자동 생성)

| 아이디 | 이름 | 역할 | 할 수 있는 일 |
| --- | --- | --- | --- |
| `master` | 김담당 | 담당자(약무정보) | 점검 결과 처리 · 연결 변경 제안 · 공고 업로드 |
| `approver` | 이승인 | 승인자(약제부 책임) | 제안 승인·반려 |
| `admin` | 박관리 | 관리자(전산팀) | 전부 + 표준코드 적재 · 샘플 적재 · 식약처 수집 |

비밀번호는 세 계정 모두 `application-local.yml`의 `medicode.seed.password` 값입니다 (저장소에 올리지 않음, 팀 내부 공유). 처음 실행 때만 적용됩니다.

## API 키 넣기 (식약처 공급중단·회수)

`src/main/resources/application-local.yml`

```yaml
medicode:
  mfds:
    service-key: "공공데이터포털 일반 인증키(Decoding)"
```

요청 주소와 응답 항목 이름은 공공데이터포털 상세 페이지(2026-12-05 확인) 기준으로 `application.yml`에 넣어 두었습니다. **키만 넣으면 됩니다.**

| API | 요청 주소 | 대조 순서 |
| --- | --- | --- |
| 의약품 생산수입공급중단정보 (15057899) | `apis.data.go.kr/1471000/MdcinPrdctnIncmeSuplyService2/getMdcinPrdctnIncmeSuplyList` | 품목기준코드 → 표준코드 → 제품명+업체명 |
| 의약품 회수·판매중지 정보 (15059114) | `apis.data.go.kr/1471000/MdcinRtrvlSleStpgeInfoService05/getMdcinRtrvlSleStpgelList05` | 표준코드 → 품목기준코드 |

공공데이터포털에서 두 API를 **활용 신청**한 뒤 일반 인증키(Decoding)를 넣고 서버를 다시 시작합니다.
매일 06:00에 Spring Batch 작업으로 자동 수집하고, 관리자는 **자료 → 식약처 수집 → 지금 수집**으로 바로 실행할 수 있습니다. 키가 없으면 "건너뜀"으로 기록됩니다.

**급여 여부 조회(선택)**: 같은 키로 '건강보험심사평가원_약가기준정보조회서비스'(15054445, `apis.data.go.kr/B551182/dgamtCrtrInfoService1.2/getDgamtList`)도 활용 신청하면 품목 상세의 [급여 여부 조회]가 동작합니다. 다른 키를 쓰려면 `medicode.hira.service-key`에 넣습니다. 신청 전에는 "확인할 수 없음"으로 안내합니다.

## 기술 (개발환경 선정안 보완 v2 기준)

| 구분 | 사용 |
| --- | --- |
| 언어 | Java 17 (Gradle Java Toolchain 17 · Eclipse Temurin 17.0.21) |
| 서버 | Spring Boot 4.1.3 · Spring MVC · Spring Security (세션·역할·CSRF) |
| 화면 | Thymeleaf (+ thymeleaf-extras-springsecurity6) + 약간의 JavaScript (프로토타입 v3B 업무형) |
| 자동 작업 | Spring Batch JDBC 6.0 (실행 기록·재실행) + 스케줄러 |
| DB | MariaDB (이 PC는 로컬 12.3·3300 포트, 팀원은 compose.yaml의 11.8) · MyBatis 4.1.0 · Flyway (V1~V7) |
| 파일 | Apache POI 5.5.1 (xlsx) · Apache Commons CSV 1.14.1 (cp949) |
| 외부 API | Spring RestClient (식약처 공급중단·회수 · 심평원 약가기준정보) |
| 빌드·시험 | Gradle 9.9.3 Wrapper · JUnit 5 + Spring Boot Test · GitHub Actions |

자세한 내용은 [DEVELOPMENT.md](DEVELOPMENT.md), 기능별 시험 순서와 기대값은 [docs/테스트_가이드.md](docs/테스트_가이드.md)를 보세요.

## 구현 현황 (요구사항 명세서 v1.1.0 기준)

MDC-001~031을 모두 구현했습니다. 요구사항별 화면과 확인 방법은 [docs/테스트_가이드.md 1절](docs/테스트_가이드.md)에 있습니다.

| 묶음 | 요구사항 | 비고 |
| --- | --- | --- |
| 로그인·권한·감사 | MDC-001 · 002 · 022 | 5회 실패 10분 잠금, 제안자≠승인자, 감사 이력 수정·삭제를 DB 권한으로 차단 |
| 데이터 들여오기 | MDC-003 · 004 · 005 · 006 · 007 · 009 · 021 · 027 | 표준코드 2개 판 · 입찰 공고 19건 → 원내코드 1,859개, 식약처 수집은 API 키 필요 |
| 연결·점검 | MDC-010 · 011 · 013~019 | LINK · CHK-001~006 · 010 · 012, 미연결 후보 제시 |
| 처리·승인 | MDC-008 · 012 · 020 · 023 | 연결 변경 제안 → 승인 → 자동 재점검(신규·유지·재발·해소), CSV 앞자리 0 보존 |
| 현황·정확도 | MDC-024 · 025 · 026 | 대시보드, 가상 품목 18개 정확도 측정, 급여 여부 조회(API 활용 신청 필요) |
| 공통 | MDC-028~031 | 가상 병원 표기, 원본 보존, 업무형 화면, Gradle · Java 17 · GitHub Actions |

현재 숫자 (샘플 일괄 적재 직후): 원내코드 1,859 · 연결률 97.7% · 문제 건수 65 · 점검 정확도 18/18 (오탐·미탐 0).

## 데이터

원본은 각자 `data/` 에 받습니다. `data/README.md` 말고는 저장소에 올라가지 않습니다. 파일 이름 규칙은 [data/README.md](data/README.md)를 봅니다.

| 데이터 | 받는 곳 |
| --- | --- |
| 심평원 의약품 표준코드 CSV (2025-10-31, 2026-08-31판) | 공공데이터포털 15067462 |
| 일산병원 2026 입찰 내역서 19건, 정기입찰 제조사변경 안내 | 일산병원 입찰정보 게시판 (팀 내부 분석용) |
| 식약처 공급중단(15057899) · 회수(15059114), 심평원 약가기준정보(15054445) | 공공데이터포털 API (활용 신청 후 키 발급) |

## 저장소에 올리면 안 되는 것

- `src/main/resources/application-local.yml` (DB 비밀번호 · 시연 비밀번호 · API 키)
- `data/` 의 원본 CSV · 엑셀, `uploads/`, DB 덤프
- 병원 자료에 나오는 직원 이름, 실제 환자 정보

`.gitignore` 가 막고 있지만 커밋 전에 `git status` 로 한 번 더 봅니다. 실수로 올렸다면 [CONTRIBUTING.md 7절](CONTRIBUTING.md)대로 키를 다시 발급받고 팀에 알립니다.

## AI 도구

팀 규칙은 [AGENTS.md](AGENTS.md) 한 곳에 있고, 도구가 자동으로 읽습니다 (Claude Code는 `CLAUDE.md` → `AGENTS.md`). AI 도구도 사람 확인 없이 커밋·push·merge하지 않습니다.
