-- MediCode 초기 스키마 (Flyway V1)
-- 일산병원 입찰 공고 + 심평원 의약품 표준코드를 대조해 검토 대상을 관리한다.

-- 사용자 (담당자 MASTER · 승인자 APPROVER · 관리자 ADMIN)
CREATE TABLE app_user (
    user_id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    login_id      VARCHAR(30)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    name          VARCHAR(30)  NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    role_label    VARCHAR(40)  NOT NULL,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 심평원 표준코드 버전 (기준일별 보관)
CREATE TABLE std_version (
    version_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    base_date  DATE         NOT NULL UNIQUE,
    file_name  VARCHAR(200) NOT NULL,
    row_count  INT          NOT NULL DEFAULT 0,
    loaded_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    loaded_by  VARCHAR(30)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 심평원 표준코드 행 (판마다 약 31만 행). 코드는 문자열로 저장해 앞자리 0을 보존한다.
CREATE TABLE std_code (
    version_id      BIGINT       NOT NULL,
    std_code        VARCHAR(13)  NOT NULL,
    std9            VARCHAR(9)   NOT NULL,   -- 표준코드 4~12번째 자리
    std8            VARCHAR(8)   NOT NULL,   -- 표준코드 4~11번째 자리 (업체+품목)
    rep_code        VARCHAR(13),
    rep9            VARCHAR(9),               -- 대표코드 4~12번째 자리 (MDC-010 ②-1)
    product_code    VARCHAR(9),               -- 제품코드(보험코드), 8자리는 앞에 0을 붙여 9자리
    item_code       VARCHAR(20),              -- 품목기준코드
    product_name    VARCHAR(500),
    company         VARCHAR(200),
    spec            VARCHAR(500),
    form_type       VARCHAR(60),
    pack_type       VARCHAR(60),
    rx_type         VARCHAR(30),
    ingredient_code VARCHAR(30),
    cancel_date     VARCHAR(10),
    transfer_start  VARCHAR(10),
    transfer_end    VARCHAR(10),
    atc_code        VARCHAR(30),
    special_mgmt    VARCHAR(60),
    PRIMARY KEY (version_id, std_code),
    KEY ix_std_product (version_id, product_code),
    KEY ix_std_std9 (version_id, std9),
    KEY ix_std_std8 (version_id, std8),
    KEY ix_std_rep9 (version_id, rep9),
    KEY ix_std_item (version_id, item_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 두 버전 비교 결과
CREATE TABLE std_compare (
    old_version_id BIGINT NOT NULL,
    new_version_id BIGINT NOT NULL,
    cnt_new        INT NOT NULL,
    cnt_removed    INT NOT NULL,
    cnt_common     INT NOT NULL,
    cnt_cancel     INT NOT NULL,
    cnt_transfer   INT NOT NULL,
    cnt_company    INT NOT NULL,
    cnt_any        INT NOT NULL,
    hosp_affected  INT NOT NULL,
    computed_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (old_version_id, new_version_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 일산병원 입찰 공고
CREATE TABLE bid_notice (
    notice_id   BIGINT AUTO_INCREMENT PRIMARY KEY,
    post_no     VARCHAR(20)  NOT NULL UNIQUE,
    kind        VARCHAR(40)  NOT NULL,
    notice_date DATE         NOT NULL,
    notice_year INT          NOT NULL,
    file_name   VARCHAR(200) NOT NULL,
    form_type   VARCHAR(10)  NOT NULL,   -- 정기형 / 수시형
    row_count   INT          NOT NULL DEFAULT 0,
    new_codes   INT          NOT NULL DEFAULT 0,
    uploaded_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    uploaded_by VARCHAR(30)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 공고 원본 행 (수정하지 않는다)
CREATE TABLE bid_row (
    row_id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    notice_id      BIGINT       NOT NULL,
    row_no         INT          NOT NULL,
    hosp_code      VARCHAR(40)  NOT NULL,
    std_col        VARCHAR(40),             -- "표준코드" 열 (실제로는 9자리 보험코드)
    ingredient     VARCHAR(500),
    spec           VARCHAR(200),
    group_name     VARCHAR(100),
    toejang        VARCHAR(5),
    form_class     VARCHAR(60),
    efficacy       VARCHAR(120),
    pay_type       VARCHAR(20),
    unit           VARCHAR(40),
    product_name   VARCHAR(300),
    company        VARCHAR(200),
    cand_codes     VARCHAR(200),            -- 입찰 후보 제품코드1~5 (쉼표 구분)
    cand_companies VARCHAR(600),
    KEY ix_bid_row_notice (notice_id),
    KEY ix_bid_row_code (hosp_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 원내코드 기준으로 병합한 병원 약품 목록
CREATE TABLE hosp_item (
    hosp_code         VARCHAR(40) PRIMARY KEY,
    item_year         INT          NOT NULL,
    std_col           VARCHAR(40),
    ingredient        VARCHAR(500),
    spec              VARCHAR(200),
    group_name        VARCHAR(100),
    toejang           VARCHAR(5),
    form_class        VARCHAR(60),
    pay_type          VARCHAR(20),
    product_name      VARCHAR(300),
    company           VARCHAR(200),
    cand_codes        VARCHAR(200),
    cand_companies    VARCHAR(600),           -- 입찰선정회사1~5 (업체명 확인용)
    first_notice_id   BIGINT,
    first_notice_date DATE,
    appear_count      INT NOT NULL DEFAULT 1,
    updated_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 승인으로 바뀐 현재 연결 (공고 원본은 그대로 두고 여기만 바꾼다)
CREATE TABLE link_override (
    hosp_code   VARCHAR(40) PRIMARY KEY,
    from_code   VARCHAR(40),
    to_code     VARCHAR(9)  NOT NULL,
    proposal_id BIGINT,
    approved_by VARCHAR(30),
    approved_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 품목별 연결·점검 계산 결과 (재점검 때마다 다시 만든다)
CREATE TABLE item_link (
    hosp_code       VARCHAR(40) PRIMARY KEY,
    version_id      BIGINT,
    cur_code        VARCHAR(40),
    code_format     VARCHAR(10),
    link_type       VARCHAR(30),
    link_note       VARCHAR(300),            -- 연결 근거 · 확인 필요 사유
    product_name    VARCHAR(500),
    company         VARCHAR(200),
    spec            VARCHAR(500),
    rep_code        VARCHAR(13),
    item_code       VARCHAR(20),
    special_mgmt    VARCHAR(60),
    cancel_date     VARCHAR(10),
    cancel_before   TINYINT NOT NULL DEFAULT 0,
    transfer_end    VARCHAR(10),
    transfer_before TINYINT NOT NULL DEFAULT 0,
    succ_company    VARCHAR(200),
    succ_name       VARCHAR(500),
    succ_code       VARCHAR(9),
    succ_src        VARCHAR(20),
    succ_s8         VARCHAR(8),
    succ_rep        VARCHAR(13),
    succ_alt        INT NOT NULL DEFAULT 0,
    succ_in_cand    TINYINT NOT NULL DEFAULT 0,
    strength_flag   VARCHAR(30),
    narc_flag       VARCHAR(30),
    computed_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 점검 결과 (규칙 × 원내코드)
CREATE TABLE check_result (
    rule_id        VARCHAR(10)  NOT NULL,
    hosp_code      VARCHAR(40)  NOT NULL,
    group_key      VARCHAR(40),
    cause          VARCHAR(400),
    priority       VARCHAR(20),
    active         TINYINT      NOT NULL DEFAULT 1,
    status         VARCHAR(20)  NOT NULL DEFAULT '미처리',
    memo           VARCHAR(1000),
    processed_by   VARCHAR(30),
    processed_at   DATETIME,
    first_run_id   BIGINT,
    last_run_id    BIGINT,
    PRIMARY KEY (rule_id, hosp_code),
    KEY ix_check_code (hosp_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 점검 실행 기록 (신규·유지·재발·해소)
CREATE TABLE check_run (
    run_id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    trigger_text VARCHAR(200) NOT NULL,
    version_id   BIGINT,
    cnt_new      INT NOT NULL DEFAULT 0,
    cnt_keep     INT NOT NULL DEFAULT 0,
    cnt_reopen   INT NOT NULL DEFAULT 0,
    cnt_resolved INT NOT NULL DEFAULT 0,
    total_active INT NOT NULL DEFAULT 0,
    run_by       VARCHAR(30)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE check_run_item (
    run_id    BIGINT      NOT NULL,
    rule_id   VARCHAR(10) NOT NULL,
    hosp_code VARCHAR(40) NOT NULL,
    kind      VARCHAR(10) NOT NULL,   -- 신규 / 재발 / 해소
    PRIMARY KEY (run_id, rule_id, hosp_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 연결 변경 제안·결재
CREATE TABLE link_proposal (
    proposal_id    BIGINT AUTO_INCREMENT PRIMARY KEY,
    hosp_code      VARCHAR(40)  NOT NULL,
    from_code      VARCHAR(40),
    to_code        VARCHAR(9)   NOT NULL,
    reason         VARCHAR(1000) NOT NULL,
    proposer_id    BIGINT       NOT NULL,
    proposer_name  VARCHAR(30)  NOT NULL,
    proposed_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status         VARCHAR(10)  NOT NULL DEFAULT '승인 대기',
    decided_by_id  BIGINT,
    decided_by     VARCHAR(30),
    decided_at     DATETIME,
    opinion        VARCHAR(1000),
    KEY ix_prop_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 감사 이력 (INSERT만 한다)
CREATE TABLE audit_log (
    log_id     BIGINT AUTO_INCREMENT PRIMARY KEY,
    logged_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    user_name  VARCHAR(30),
    role_label VARCHAR(40),
    action     VARCHAR(60)  NOT NULL,
    target     VARCHAR(200),
    detail     VARCHAR(2000),
    KEY ix_audit_target (target)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 제조사 변경 안내
CREATE TABLE maker_change (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    seq_no         VARCHAR(10),
    form_class     VARCHAR(60),
    pay_type       VARCHAR(20),
    after_code     VARCHAR(20),
    after_name     VARCHAR(300),
    after_company  VARCHAR(200),
    before_code    VARCHAR(20),
    before_name    VARCHAR(300),
    before_company VARCHAR(200),
    file_name      VARCHAR(200),
    uploaded_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 식약처 공급중단·회수 공지
CREATE TABLE mfds_notice (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    notice_key   VARCHAR(250) NOT NULL UNIQUE,
    kind         VARCHAR(20)  NOT NULL,   -- 회수 / 공급중단
    item_seq     VARCHAR(20),             -- 품목기준코드
    std_code     VARCHAR(20),
    item_name    VARCHAR(500),
    company      VARCHAR(200),
    reason       VARCHAR(1000),
    notice_date  VARCHAR(20),
    collected_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE mfds_match (
    notice_id BIGINT      NOT NULL,
    hosp_code VARCHAR(40) NOT NULL,
    match_by  VARCHAR(20) NOT NULL,
    PRIMARY KEY (notice_id, hosp_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
