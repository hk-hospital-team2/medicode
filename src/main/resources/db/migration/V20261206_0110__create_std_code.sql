-- 기준정보: 심평원 의약품 표준코드 판·행·판 비교(MDC-003, MDC-004, MDC-005, MDC-029)
-- 코드는 모두 문자열(앞자리 0 보존). 원본 CSV 줄은 raw_line 에 그대로 남긴다(원본 불변).

CREATE TABLE std_code_version (
    version_id     BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    base_date      DATE          NOT NULL,
    file_name      VARCHAR(200)  NOT NULL,
    row_count      INT           NOT NULL DEFAULT 0,
    skipped_count  INT           NOT NULL DEFAULT 0,
    is_current     BOOLEAN       NOT NULL DEFAULT FALSE,   -- 현재 판은 하나만(적재 서비스가 바꿈)
    loaded_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    loaded_by      BIGINT        NULL,
    CONSTRAINT uk_std_version_base_date UNIQUE (base_date),   -- 같은 기준일 재적재 거부(409)
    CONSTRAINT fk_std_version_loaded_by FOREIGN KEY (loaded_by) REFERENCES app_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 포장 단위 한 행. std9·rep9 는 13자리 코드의 4~12번째 자리(= 9자리 보험코드 자리)로 DB가 계산한다.
-- 적재할 때 std9·rep9 에는 값을 넣지 않는다(INSERT 열 목록에서 뺀다).
CREATE TABLE std_code (
    std_id             BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    version_id         BIGINT        NOT NULL,
    std_code           VARCHAR(13)   NOT NULL,              -- CHAR는 계산 열(SUBSTRING)에 쓸 수 없어 VARCHAR
    rep_code           VARCHAR(13)   NULL,
    product_code       CHAR(9)       NULL,                  -- 제품코드(개정후), 8자리는 앞에 0을 붙여 9자리
    std9               CHAR(9)       AS (SUBSTRING(std_code, 4, 9)) PERSISTENT,
    rep9               CHAR(9)       AS (SUBSTRING(rep_code, 4, 9)) PERSISTENT,
    item_seq           VARCHAR(9)    NULL,                  -- 품목기준코드(식약처 대조 키)
    product_name       VARCHAR(300)  NOT NULL,
    company            VARCHAR(100)  NULL,
    company_norm       VARCHAR(100)  NULL,                  -- (주)·㈜·주식회사·(유)·공백·마침표를 지운 값(MDC-010)
    spec               VARCHAR(200)  NULL,
    special_class      VARCHAR(20)   NULL,                  -- 특수관리약품구분(마약 등)
    cancel_date        DATE          NULL,
    transfer_end_date  DATE          NULL,                  -- 9999-12-31(끝 없음)은 NULL
    raw_line           TEXT          NOT NULL,
    CONSTRAINT uk_std_code UNIQUE (version_id, std_code),
    CONSTRAINT fk_std_code_version FOREIGN KEY (version_id) REFERENCES std_code_version (version_id),
    INDEX ix_std_product_code (version_id, product_code),
    INDEX ix_std_rep9 (version_id, rep9),
    INDEX ix_std_std9 (version_id, std9),
    INDEX ix_std_item_seq (version_id, item_seq),
    INDEX ix_std_product_name (version_id, product_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE std_compare (
    compare_id         BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    from_version_id    BIGINT        NOT NULL,
    to_version_id      BIGINT        NOT NULL,
    added              INT           NOT NULL DEFAULT 0,
    removed            INT           NOT NULL DEFAULT 0,
    cancelled          INT           NOT NULL DEFAULT 0,
    transfer_ended     INT           NOT NULL DEFAULT 0,
    company_changed    INT           NOT NULL DEFAULT 0,
    changed_total      INT           NOT NULL DEFAULT 0,
    changed_ratio      DECIMAL(5,2)  NOT NULL DEFAULT 0,    -- 바뀐 비율(%)
    hospital_affected  INT           NOT NULL DEFAULT 0,
    created_at         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_std_compare UNIQUE (from_version_id, to_version_id),
    CONSTRAINT fk_std_compare_from FOREIGN KEY (from_version_id) REFERENCES std_code_version (version_id),
    CONSTRAINT fk_std_compare_to FOREIGN KEY (to_version_id) REFERENCES std_code_version (version_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
