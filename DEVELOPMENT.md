# MediCode 실행 가이드 (DEVELOPMENT)

![시스템 아키텍처](docs/MediCode_시스템아키텍처_v0.1.png)

## 1. 준비물

| 항목 | 이 PC | 다른 팀원 PC |
| --- | --- | --- |
| JDK | Gradle 실행용 21 + 컴파일·실행용 17(Gradle이 자동으로 받음) | Eclipse Temurin 17 |
| DB | 로컬 MariaDB 12.3, 3300 포트 | MariaDB 11.8 LTS 설치 또는 `docker compose up -d` |
| 빌드 | Gradle 9.9.3 Wrapper (`gradlew.bat`, 처음 실행 때 자동 준비) | 같음 |
| IDE | IntelliJ IDEA 또는 VS Code | 같음 |

## 2. 설정 파일

`src/main/resources/application-local.yml` (Git 제외, 예시는 `application-local.example.yml`)

```yaml
spring:
  datasource:                      # 앱 계정 (Flyway V3가 만들고 권한을 줌)
    url: jdbc:mariadb://127.0.0.1:3300/medicode?connectTimeout=3000
    username: medicode_app
    password: "앱 계정 비밀번호"
  flyway:                          # 관리 계정 (테이블 생성·변경)
    url: jdbc:mariadb://127.0.0.1:3300/medicode?createDatabaseIfNotExist=true&connectTimeout=3000
    user: root
    password: "관리 계정 비밀번호"
    placeholders:
      app_user: medicode_app
      app_password: "앱 계정 비밀번호"
medicode:
  seed:
    password: "시연 계정 비밀번호"   # master · approver · admin 공통, 처음 실행 때만 적용
  sample-dir: data
  mfds:
    service-key: "공공데이터포털 일반 인증키"   # 비워 두면 식약처 수집을 건너뜀
  hira:
    service-key: ""   # 급여 여부 조회(MDC-026). 비우면 위 mfds 키를 씀 (약가기준정보조회서비스 활용 신청 필요)
```

- `application-local.yml` 은 `.gitignore` 가 막고 있어 저장소에 올라가지 않습니다. 팀원에게는 슬랙 DM 등으로 따로 전합니다.
- 비밀값을 새로 더할 때는 `application-local.example.yml` 에 자리표시 값(`YOUR_...`)만 적습니다.
- 환경 변수로도 줄 수 있습니다: `DB_APP_PASSWORD` · `DB_ADMIN_PASSWORD` · `SEED_PASSWORD` · `MEDICODE_SAMPLE_DIR` · `MEDICODE_UPLOAD_DIR`

## 3. 실행

```powershell
powershell -ExecutionPolicy Bypass -File run\backend.ps1
```

- 처음 실행 때 Flyway가 `medicode` DB에 업무 테이블 17개 · Spring Batch 테이블 · 앱 계정을 만들고, 시연 계정 3개를 만듭니다.
- 접속: http://localhost:8080 (화면과 서버가 한 프로그램)
- 직접 실행: `.\gradlew.bat bootRun` (Git Bash·macOS: `./gradlew bootRun`)
- 시연 JAR 만들기: `.\gradlew.bat build` → `java -jar build\libs\medicode-backend-0.1.0.jar` (JDK 17 이상, 저장소 맨 위에서 실행해야 `data` 폴더를 찾음)

## 4. 처음 데이터 넣기

관리자(`admin`)로 로그인 → **자료 → 공고 적재 → 샘플 일괄 적재** (Spring Batch 작업 `sampleLoadJob`, 약 1분)

1. 심평원 표준코드 2개 판 적재 (2025-10-31 → 2026-08-31, 판마다 약 31만 행) 후 두 판 비교
2. 일산병원 입찰 내역서 19건 적재 → 원내코드 기준 병합
3. 제조사 변경 안내 67건 적재
4. 자동 재점검 1회 → 대시보드에 결과 표시

진행 상황은 같은 화면의 "자동 작업 실행 기록"에서 봅니다 (10초마다 새로고침). 실패한 작업은 관리자가 [재실행]으로 같은 입력으로 다시 돌릴 수 있습니다.

## 5. 시연 흐름

1. **대시보드**: 문제 건수, 최근 재점검 결과(신규·유지·재발·해소), 규칙별 현황
2. **점검 작업 → CHK-004 양도양수 종료**: 우선 검토 품목 선택 → 오른쪽 후속 코드 근거 확인 → "후속 코드로 연결 제안" 저장 (담당자 `master`)
3. **승인함**: 같은 계정으로는 승인 버튼이 막힘 → 승인자 `approver`로 다시 로그인해 승인
4. 승인하면 현재 연결이 바뀌고 자동 재점검 → 대시보드에 "해소 1건"
5. **점검 작업 → CHK-005 중복 후보**: 한 품목을 정상(예외)으로 저장하면 같은 그룹이 함께 처리됨
6. **품목 마스터**: CSV 내보내기 (현재 연결 기준, 앞자리 0 보존)

## 6. 점검 규칙과 계산 방식

| 규칙 | 조건 | 비고 |
| --- | --- | --- |
| LINK | 포장 표준코드로만 맞고 업체명이 다르거나 비교 불가 | 자동 연결 안 함 · 연결 변경 제안으로 처리 |
| CHK-001 | "표준코드" 열이 9자리 숫자가 아님 | 원료 등은 '코드 대상 아님' 일괄 처리 |
| CHK-002 | 9자리인데 심평원에 없음 | 일산 0건 → 현황 → 점검 정확도에서 가상 품목을 넣어 시연 |
| CHK-003 | 연결된 모든 포장에 취소일자 | 첫 공고일 전/후 구분 |
| CHK-004 | 연결된 모든 포장에 실제 양도양수 종료일 | 공고 후(종료일이 첫 공고일 뒤) / 전환 중(입찰 후보에 다른 코드 있음) / 우선 검토(그 밖), 후속 코드 제시 |
| CHK-005 | 같은 9자리 코드가 여러 원내코드에 | 그룹 단위 처리, 문제 건수에 그룹 수로 포함 |
| CHK-006 | 공고마다 같은 원내코드에 다른 보험코드 | |
| CHK-010 | 공식 마약인데 입찰그룹에 마약 표시 없음 (또는 마약 그룹인데 공식 마약 아님) | 일산 0건 → 가상 품목으로 시연 · 향정은 데이터 없음 |
| CHK-012 | 병원 규격 숫자가 공식 규격·제품명에 없음 | 참고용, 문제 건수 제외 |
| MFDS | 식약처 공급중단·회수와 대조된 품목 | API 키 필요, 문제 건수 제외 |

- 코드 연결 (명세서 v1.1.0 MDC-010): ① 심평원 **제품코드** → ②-1 **대표코드** 4~12번째 자리 → ②-2 **포장 표준코드** 4~12번째 자리(업체명이 같을 때만 자동 연결, 다르거나 비교할 수 없으면 'LINK 연결 확인 필요'로 두고 연결 변경 제안으로 처리) → ③ 연결 없음
- 업체명은 팀 이슈 I-19 규칙으로 비교합니다: (주)·㈜·주식회사·(유)·공백·마침표·쉼표·붙임표를 지우고, 한쪽 이름이 다른 쪽을 포함하면 같은 업체입니다 (정답표 일치 137 · 다름 12 · 비교 불가 14).
- 점검 정확도(MDC-025): 정답을 심은 가상 품목 18개(원내코드 `ZDEMO-`)를 같은 점검 엔진에 메모리로 넣어 규칙별 정탐·오탐·미탐을 셉니다. 보험코드는 현재 심평원 판에서 조건에 맞는 실제 코드를 골라 쓰므로 판이 바뀌어도 다시 계산됩니다.
- 후속 코드: 같은 품목기준코드 · 다른 업체 · 사용 중 제품 중 함량 숫자와 입찰 후보가 맞는 제품.
  보험코드는 ① 심평원 제품코드 → ② 앞 8자리가 같은 입찰 후보 → ③ 둘 다 없으면 '확인 필요'(자동 입력 안 함)

## 7. 시험

```powershell
.\gradlew.bat test     # 규칙 단위 시험 22개, DB 없이 돈다
.\gradlew.bat build    # 컴파일 + 시험 + JAR
```

| 시험 | 확인하는 것 |
| --- | --- |
| `RulesTest` (10) | 9자리 코드, 양도양수 종료일, 업체명 비교(법인 표기·I-19), 함량 숫자, 공고·표준코드 파일 이름 읽기(없는 날짜 포함), 검색어 `%`·`_` 글자 그대로, 근거 1,000자 제한, 심평원 날짜 yyyy-MM-dd 통일 |
| `CandidateServiceTest` (5) | 미연결 후보: 영문→한글 성분 사전, 긴 성분명 일부 일치 제외, 점수 순서 |
| `PayParseTest` (4) | 급여 조회 응답(JSON·XML) 읽기, 인증 오류 안내 |
| `JobMessageTest` (3) | 자동 작업 실패 사유 문구 정리 (MyBatis 오류에서 원인 꺼내기) |

- 결과 보고서: `build\reports\tests\test\index.html`
- PR을 올리면 GitHub Actions(`.github/workflows/ci.yml`)가 같은 `./gradlew build` 를 돌립니다.
- 화면까지 이어진 기능 확인은 [docs/테스트_가이드.md](docs/테스트_가이드.md) 순서로 합니다.

## 8. DB 구조 바꾸기

- 테이블 변경은 `src/main/resources/db/migration/` 에 **새 번호 파일**(`V8__설명.sql`)로만 합니다. 이미 적용된 V1~V7은 고치지 않습니다.
- 새 테이블을 만들면 같은 파일에 앱 계정(`medicode_app`) 권한(GRANT)도 넣습니다.
- 테이블 목록과 계정 구조는 [docs/데이터베이스_구조.md](docs/데이터베이스_구조.md)를 봅니다.
- 처음 상태로 되돌리기: 서버 중지 → `DROP DATABASE medicode;` · `DROP USER 'medicode_app'@'localhost';` · `DROP USER 'medicode_app'@'%';` → 서버 시작 → 샘플 일괄 적재

## 9. 문제 해결

| 증상 | 확인 |
| --- | --- |
| DB 연결 실패 | MariaDB 서비스가 켜져 있는지, 포트(3300)와 비밀번호 |
| 표준코드 적재 실패 "열 구성이 다릅니다" | 심평원 약가마스터 **의약품표준코드** CSV(22개 열)인지 |
| 공고 적재 실패 | 내역서에 "약품코드"·"표준코드" 열이 있는지 |
| 식약처 수집 "건너뜀" | application-local.yml의 API 키, 공공데이터포털 활용 신청 여부 |
| 급여 여부 "서비스 키가 이 API에 등록되지 않았습니다" | 공공데이터포털에서 '건강보험심사평가원_약가기준정보조회서비스'(15054445) 활용 신청 (자동 승인, 반영까지 1시간 정도 걸릴 수 있음) |
| 감사 이력 수정이 거부됨 | 정상입니다. 앱 계정은 audit_log를 조회·추가만 할 수 있습니다 |
| 로그인 잠김 | 5회 실패 시 10분 잠금 |
