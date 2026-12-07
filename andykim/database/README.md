# database — MediCode DB 구조

DB 생성·변경 SQL은 Flyway 번호 파일로 관리합니다: `backend/src/main/resources/db/migration/`

| 파일 | 내용 |
| --- | --- |
| `V1__init.sql` | 업무 테이블 (아래 표) |
| `V2__spring_batch.sql` | Spring Batch JDBC 실행 기록 테이블 (`BATCH_*`, spring-batch-core 6.0.6 MariaDB 스키마) |
| `V3__app_account.sql` | 앱 계정 `medicode_app` 생성 · 테이블별 권한 (`audit_log`는 SELECT·INSERT만, MDC-022) |
| `V4__mfds_std_codes.sql` | 식약처 회수 공지의 표준코드 칸 넓히기 (여러 코드가 쉼표로 옴) |
| `V5__audit_ip.sql` | 감사 이력에 접속 IP 열 추가 (MDC-022) |
| `V6__demo_items.sql` | 시연용 가상 품목 구분값 (CHK-002·CHK-010 시연, MDC-028) |

앱이 시작될 때 자동으로 적용되므로 따로 실행하지 않습니다. 구조를 바꿀 때는 `V7__설명.sql`처럼 새 번호 파일을 추가합니다 (이미 적용된 파일은 고치지 않습니다).

| 영역 | 테이블 | 설명 |
| --- | --- | --- |
| 사용자 | `app_user` | 담당자 · 승인자 · 관리자 (BCrypt) |
| 심평원 | `std_version`, `std_code`, `std_compare` | 표준코드 판(기준일)별 보관 · 두 판 비교 결과 |
| 병원 | `bid_notice`, `bid_row`, `hosp_item` | 입찰 공고 · 공고 원본 행(수정 안 함) · 원내코드 기준 병합 목록 |
| 연결 | `link_override`, `item_link` | 승인된 현재 연결 · 품목별 연결·후속 코드 계산 결과 |
| 점검 | `check_result`, `check_run`, `check_run_item` | 규칙×원내코드 결과(상태·근거) · 재점검 기록(신규·유지·재발·해소) |
| 승인 | `link_proposal` | 연결 변경 제안 · 결재 |
| 기록 | `audit_log`, `BATCH_*` | 감사 이력(앱 계정은 조회·추가만) · 자동 작업 실행 기록(Spring Batch) |
| 변경 확인 | `maker_change`, `mfds_notice`, `mfds_match` | 제조사 변경 안내 · 식약처 공지 · 원내 품목 대조 |

## 접속 (금융프로젝트와 같은 설정)

- 이 PC: MariaDB 12.3 · 포트 **3300** (3306은 MySQL) · DB 이름 `medicode`
- 계정은 둘로 나눕니다: 관리 계정(Flyway, 테이블 생성·변경)과 앱 계정(`medicode_app`, 앱 접속). 비밀번호는 `application-local.yml`에만 둡니다 (Git 제외).
- 확인 방법: 앱 계정으로 `UPDATE audit_log ...`를 실행하면 `ERROR 1142 ... UPDATE command denied`가 나와야 합니다.
- 새 테이블을 만드는 V7 이후 파일에는 앱 계정 권한(GRANT)도 함께 넣어야 합니다 (MariaDB 11.8은 DENY가 없어 테이블마다 권한을 줌).
- MariaDB가 없는 팀원은 `compose.yaml`로 MariaDB 11.8을 띄웁니다.
