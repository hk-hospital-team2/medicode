-- 점검: 규칙 목록·실행(재점검) 한 번·검토 대상(MDC-013~020, MDC-024, MDC-027)
-- 결과는 '오류'가 아니라 '검토 대상'이다(MDC-028). 담당자가 조치 완료(DONE)·정상 예외(EXCEPT)로 처리한다.

CREATE TABLE check_rule (
    rule_id              VARCHAR(10)   NOT NULL PRIMARY KEY,
    name                 VARCHAR(100)  NOT NULL,
    priority             CHAR(1)       NOT NULL,            -- M(Must) / S(Should)
    counts_in_dashboard  BOOLEAN       NOT NULL DEFAULT TRUE,
    count_by_group       BOOLEAN       NOT NULL DEFAULT FALSE,
    CONSTRAINT ck_check_rule_priority CHECK (priority IN ('M', 'S'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 규칙 10개(기능정의서 2.2). CHK-012(참고)는 대시보드 문제 건수에서 빼고, CHK-005는 그룹 수로 센다.
INSERT INTO check_rule (rule_id, name, priority, counts_in_dashboard, count_by_group) VALUES
    ('CHK-001', '보험코드 형식 오류(9자리 숫자 아님)',        'M', TRUE,  FALSE),
    ('CHK-002', '공식 목록 미등록(현재 판에 없음)',          'S', TRUE,  FALSE),
    ('CHK-003', '허가 취소된 코드 사용',                    'M', TRUE,  FALSE),
    ('CHK-004', '양도양수로 사용이 끝난 코드',               'M', TRUE,  FALSE),
    ('CHK-005', '같은 보험코드를 쓰는 원내코드',             'M', TRUE,  TRUE),
    ('CHK-006', '공고마다 보험코드가 다른 원내코드',          'S', TRUE,  FALSE),
    ('CHK-010', '마약 지정 품목의 병원 표시 누락',           'S', TRUE,  FALSE),
    ('CHK-012', '병원 규격 함량이 공식 규격에 없음(참고)',     'S', FALSE, FALSE),
    ('EXT-001', '식약처 공급중단 보고에 걸린 원내 품목',      'M', TRUE,  FALSE),
    ('EXT-002', '식약처 회수·판매중지에 걸린 원내 품목',      'M', TRUE,  FALSE);

CREATE TABLE check_run (
    run_id        BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    trigger_type  VARCHAR(10)  NOT NULL,                    -- 무엇 때문에 돌았나
    version_id    BIGINT       NOT NULL,                    -- 기준 판(MDC-029: 결과에 기준일을 남김)
    started_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at   DATETIME     NULL,
    new_cnt       INT          NOT NULL DEFAULT 0,
    keep_cnt      INT          NOT NULL DEFAULT 0,
    reopen_cnt    INT          NOT NULL DEFAULT 0,
    resolved_cnt  INT          NOT NULL DEFAULT 0,
    CONSTRAINT ck_check_run_trigger CHECK (trigger_type IN ('LOAD', 'APPROVE', 'MFDS', 'MANUAL')),
    CONSTRAINT fk_check_run_version FOREIGN KEY (version_id) REFERENCES std_code_version (version_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 검토 대상 한 건 = (규칙, 품목, 그룹). 재점검 때 같은 키가 또 나오면 원인 값을 비교해 KEEP/REOPEN,
-- 이번에 안 나온 키는 RESOLVED 로 바꾼다(행을 지우지 않음).
CREATE TABLE check_result (
    result_id       BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    rule_id         VARCHAR(10)   NOT NULL,
    item_id         BIGINT        NOT NULL,
    group_key       VARCHAR(20)   NOT NULL DEFAULT '',     -- CHK-005 그룹(같은 보험코드), 그 밖은 빈 값
    cause_value     VARCHAR(500)  NOT NULL,                 -- 원인 값(재발 판정에 씀)
    detail_json     JSON          NULL,                     -- 후속 코드 후보·근거, 취소일 등
    priority_flag   VARCHAR(10)   NULL,
    first_run_id    BIGINT        NOT NULL,
    last_run_id     BIGINT        NOT NULL,
    run_state       VARCHAR(10)   NOT NULL DEFAULT 'NEW',
    status          VARCHAR(10)   NOT NULL DEFAULT 'OPEN',
    note            VARCHAR(500)  NULL,                     -- 처리 근거(DONE·EXCEPT면 서비스가 필수로 받음)
    handled_by      BIGINT        NULL,
    handled_at      DATETIME      NULL,
    mfds_notice_id  BIGINT        NULL,                     -- EXT 규칙이면 원문
    is_demo         BOOLEAN       NOT NULL DEFAULT FALSE,
    CONSTRAINT uk_check_result UNIQUE (rule_id, item_id, group_key),
    CONSTRAINT ck_check_result_priority CHECK (priority_flag IS NULL OR priority_flag IN ('URGENT', 'SWITCHING', 'AFTER', 'INFO')),
    CONSTRAINT ck_check_result_run_state CHECK (run_state IN ('NEW', 'KEEP', 'REOPEN', 'RESOLVED')),
    CONSTRAINT ck_check_result_status CHECK (status IN ('OPEN', 'DONE', 'EXCEPT')),
    CONSTRAINT fk_check_result_rule FOREIGN KEY (rule_id) REFERENCES check_rule (rule_id),
    CONSTRAINT fk_check_result_item FOREIGN KEY (item_id) REFERENCES hospital_item (item_id),
    CONSTRAINT fk_check_result_first_run FOREIGN KEY (first_run_id) REFERENCES check_run (run_id),
    CONSTRAINT fk_check_result_last_run FOREIGN KEY (last_run_id) REFERENCES check_run (run_id),
    CONSTRAINT fk_check_result_handled_by FOREIGN KEY (handled_by) REFERENCES app_user (user_id),
    CONSTRAINT fk_check_result_mfds FOREIGN KEY (mfds_notice_id) REFERENCES mfds_notice (notice_id),
    INDEX ix_check_result_list (rule_id, status, run_state),
    INDEX ix_check_result_item (item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
