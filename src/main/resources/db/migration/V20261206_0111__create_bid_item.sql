-- 병원 목록: 입찰 공고·공고의 품목 행·원내코드 기준 병합 품목·연도별 목록(MDC-006~009, MDC-017)
-- 공고 행(bid_item)은 올린 그대로 두고(원본 불변), 병합 결과는 hospital_item 에 따로 만든다.

CREATE TABLE bid_notice (
    notice_id    BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    notice_no    VARCHAR(10)   NOT NULL,                    -- 게시판 글 번호
    posted_date  DATE          NOT NULL,
    kind         VARCHAR(10)   NOT NULL,
    form_type    VARCHAR(10)   NOT NULL,                    -- 양식 판별 결과
    bid_year     SMALLINT      NOT NULL,
    file_name    VARCHAR(200)  NOT NULL,
    row_count    INT           NOT NULL DEFAULT 0,
    error_count  INT           NOT NULL DEFAULT 0,
    uploaded_by  BIGINT        NULL,
    uploaded_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_bid_notice_no UNIQUE (notice_no),
    CONSTRAINT ck_bid_notice_kind CHECK (kind IN ('REGULAR', 'EXIT', 'REBID', 'ADD')),
    CONSTRAINT ck_bid_notice_form CHECK (form_type IN ('REGULAR', 'ADHOC')),
    CONSTRAINT fk_bid_notice_uploaded_by FOREIGN KEY (uploaded_by) REFERENCES app_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE bid_item (
    bid_item_id      BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    notice_id        BIGINT        NOT NULL,
    row_no           INT           NOT NULL,                -- 엑셀 행 번호(오류 안내용)
    hosp_code        VARCHAR(12)   NULL,
    ins_code_raw     VARCHAR(20)   NULL,                    -- '표준코드' 열 원본 값
    ins_code         CHAR(9)       NULL,                    -- 9자리로 맞춘 보험코드, 아니면 NULL
    ingredient       VARCHAR(300)  NULL,
    spec             VARCHAR(200)  NULL,
    form             VARCHAR(50)   NULL,
    bid_group        VARCHAR(100)  NULL,
    is_exit_prevent  BOOLEAN       NOT NULL DEFAULT FALSE,
    cand_codes       VARCHAR(100)  NULL,                    -- 입찰 후보 제품코드(쉼표, 최대 5개)
    error_reason     VARCHAR(200)  NULL,                    -- 오류 행이면 원인(정상 행만 병합)
    CONSTRAINT uk_bid_item_row UNIQUE (notice_id, row_no),
    CONSTRAINT fk_bid_item_notice FOREIGN KEY (notice_id) REFERENCES bid_notice (notice_id),
    INDEX ix_bid_item_hosp_code (hosp_code),
    INDEX ix_bid_item_ins_code (ins_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE hospital_item (
    item_id          BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    hosp_code        VARCHAR(12)   NOT NULL,
    first_notice_id  BIGINT        NOT NULL,
    appear_count     INT           NOT NULL DEFAULT 1,
    ins_code         CHAR(9)       NULL,                    -- 게시일이 늦은 공고 값
    ingredient       VARCHAR(300)  NULL,
    spec             VARCHAR(200)  NULL,
    form             VARCHAR(50)   NULL,
    bid_group        VARCHAR(100)  NULL,
    is_exit_prevent  BOOLEAN       NOT NULL DEFAULT FALSE,
    is_demo          BOOLEAN       NOT NULL DEFAULT FALSE,  -- 가상(시연용) 품목, 화면에 "시연용 데이터" 표시(MDC-028)
    merged_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_hospital_item_hosp_code UNIQUE (hosp_code),
    CONSTRAINT fk_hospital_item_notice FOREIGN KEY (first_notice_id) REFERENCES bid_notice (notice_id),
    INDEX ix_hospital_item_ins_code (ins_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 연도별 정기입찰 목록(Should, MDC-009)
CREATE TABLE year_list (
    bid_year   SMALLINT     NOT NULL,
    hosp_code  VARCHAR(12)  NOT NULL,
    ins_code   CHAR(9)      NULL,
    PRIMARY KEY (bid_year, hosp_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
