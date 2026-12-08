-- 식약처 수집 기록(MDC-027 ④): 수집할 때마다 한 줄. 실패해도 남겨서 화면에 마지막 성공 시각과 실패 까닭을 보여 준다.
-- 공지 원문은 mfds_notice(같은 공지는 한 번만), 원내 품목 대조 결과는 check_result(EXT-001·002)에 있다.

CREATE TABLE mfds_fetch (
    fetch_id        BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    trigger_type    VARCHAR(10)   NOT NULL,                 -- SCHEDULE(매일 정한 시각) / MANUAL([지금 수집])
    started_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at     DATETIME      NULL,
    success         BOOLEAN       NOT NULL DEFAULT FALSE,
    supply_total    INT           NULL,                     -- 이번에 받은 공급중단 행 수
    recall_total    INT           NULL,                     -- 이번에 받은 회수·판매중지 행 수
    inserted        INT           NULL,                     -- 그중 처음 저장한 공지 수(나머지는 이미 있음)
    matched_items   INT           NULL,                     -- 대조 뒤 공지에 걸린 원내 품목 수(EXT-001·002 합, 품목 기준)
    run_id          BIGINT        NULL,                     -- 대조 결과를 적은 점검 실행(MFDS)
    message         VARCHAR(500)  NULL,                     -- 실패 까닭(키·요청 주소는 넣지 않는다)
    requested_by    VARCHAR(50)   NULL,                     -- [지금 수집]을 누른 로그인 ID(정한 시각이면 NULL)
    CONSTRAINT ck_mfds_fetch_trigger CHECK (trigger_type IN ('SCHEDULE', 'MANUAL')),
    CONSTRAINT fk_mfds_fetch_run FOREIGN KEY (run_id) REFERENCES check_run (run_id),
    INDEX ix_mfds_fetch_success (success, finished_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
