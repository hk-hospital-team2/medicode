-- 앱 전용 DB 계정 (MDC-022 감사 이력 DB 권한 보호)
-- 테이블을 만들고 고치는 일은 관리 계정(Flyway)이 하고, 앱은 아래 계정으로만 접속한다.
-- 앱 계정은 audit_log에 SELECT·INSERT만 가진다 → 앱에서 감사 이력을 UPDATE·DELETE하면 DB가 거부한다.
-- MariaDB 11.8에는 한 테이블만 빼는 DENY가 없어(13.1부터) 테이블마다 권한을 따로 준다.
-- 새 테이블을 만드는 V4 이후 파일에도 같은 방식으로 권한을 추가해야 한다.
-- 계정 이름·비밀번호는 application-local.yml의 spring.flyway.placeholders에서 받는다.

CREATE USER IF NOT EXISTS '${app_user}'@'localhost' IDENTIFIED BY '${app_password}';
CREATE USER IF NOT EXISTS '${app_user}'@'%' IDENTIFIED BY '${app_password}';

-- 일반 업무 테이블: 읽기·쓰기
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.app_user TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.std_version TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.std_code TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.std_compare TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.bid_notice TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.bid_row TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.hosp_item TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.link_override TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.item_link TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.check_result TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.check_run TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.check_run_item TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.link_proposal TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.maker_change TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.mfds_notice TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.mfds_match TO '${app_user}'@'localhost', '${app_user}'@'%';

-- 감사 이력: 조회·추가만
GRANT SELECT, INSERT ON `${flyway:database}`.audit_log TO '${app_user}'@'localhost', '${app_user}'@'%';

-- Spring Batch 실행 기록 테이블과 시퀀스
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.BATCH_JOB_INSTANCE TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.BATCH_JOB_EXECUTION TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.BATCH_JOB_EXECUTION_PARAMS TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.BATCH_STEP_EXECUTION TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.BATCH_STEP_EXECUTION_CONTEXT TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON `${flyway:database}`.BATCH_JOB_EXECUTION_CONTEXT TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE ON `${flyway:database}`.BATCH_STEP_EXECUTION_SEQ TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE ON `${flyway:database}`.BATCH_JOB_EXECUTION_SEQ TO '${app_user}'@'localhost', '${app_user}'@'%';
GRANT SELECT, INSERT, UPDATE ON `${flyway:database}`.BATCH_JOB_INSTANCE_SEQ TO '${app_user}'@'localhost', '${app_user}'@'%';
