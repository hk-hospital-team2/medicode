-- 바깥 변경: 제조사 변경 안내 행·식약처 공급중단/회수 원문(MDC-021, MDC-027)
-- 올리거나 받은 원본은 고치지 않는다. 판정 결과만 열로 더한다.

CREATE TABLE maker_change (
    change_id         BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    source_file       VARCHAR(200)  NOT NULL,
    row_no            INT           NOT NULL,
    hosp_code_old     VARCHAR(12)   NULL,
    hosp_code_new     VARCHAR(12)   NULL,
    ins_code_old      CHAR(9)       NULL,
    ins_code_new      CHAR(9)       NULL,
    product_old       VARCHAR(300)  NULL,
    product_new       VARCHAR(300)  NULL,
    in_hospital_list  BOOLEAN       NULL,                   -- 변경 전 코드가 병원 목록에 있음
    in_candidates     BOOLEAN       NULL,                   -- 변경 후 코드가 입찰 후보에 있음
    loaded_at         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_maker_change_row UNIQUE (source_file, row_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 같은 공고는 (source, notice_key) 로 한 번만 저장한다(다시 수집해도 중복 없음).
CREATE TABLE mfds_notice (
    notice_id     BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    source        VARCHAR(10)   NOT NULL,
    notice_key    VARCHAR(50)   NOT NULL,                   -- 원문 고유 값
    item_seq      VARCHAR(9)    NULL,
    std_code      VARCHAR(13)   NULL,
    product_name  VARCHAR(300)  NULL,
    company       VARCHAR(100)  NULL,
    reason        VARCHAR(500)  NULL,
    report_date   DATE          NULL,
    raw_json      JSON          NOT NULL,                   -- 받은 원문 그대로
    fetched_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_mfds_notice UNIQUE (source, notice_key),
    CONSTRAINT ck_mfds_notice_source CHECK (source IN ('SUPPLY', 'RECALL')),
    INDEX ix_mfds_item_seq (item_seq),
    INDEX ix_mfds_std_code (std_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
