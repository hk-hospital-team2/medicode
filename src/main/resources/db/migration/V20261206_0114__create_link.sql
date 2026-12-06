-- 연결: 연결 변경 제안·결재와 원내 품목 ↔ 표준코드 연결(MDC-010, MDC-011, MDC-012)
-- 제안한 사람은 자기 제안을 승인할 수 없다(MDC-002): 서버가 막고, 아래 CHECK 가 DB에서도 한 번 더 막는다.
-- 승인되면 이전 연결은 지우지 않고 is_current = FALSE, retired_at 을 채워 보존한다.

CREATE TABLE link_proposal (
    proposal_id       BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    item_id           BIGINT        NOT NULL,
    old_ins_code      CHAR(9)       NULL,
    new_ins_code      CHAR(9)       NOT NULL,
    reason            VARCHAR(500)  NOT NULL,               -- 근거(필수)
    source_result_id  BIGINT        NULL,                   -- 출발한 검토 대상
    status            VARCHAR(10)   NOT NULL DEFAULT 'PENDING',
    proposed_by       BIGINT        NOT NULL,
    proposed_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_by        BIGINT        NULL,
    decided_at        DATETIME      NULL,
    reject_reason     VARCHAR(500)  NULL,                   -- 반려 사유(반려 시 필수, 서비스가 확인)
    precheck_json     JSON          NULL,                   -- 승인 전 확인 3가지 결과
    CONSTRAINT ck_link_proposal_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_link_proposal_two_person CHECK (decided_by IS NULL OR decided_by <> proposed_by),
    CONSTRAINT fk_link_proposal_item FOREIGN KEY (item_id) REFERENCES hospital_item (item_id),
    CONSTRAINT fk_link_proposal_result FOREIGN KEY (source_result_id) REFERENCES check_result (result_id),
    CONSTRAINT fk_link_proposal_proposed_by FOREIGN KEY (proposed_by) REFERENCES app_user (user_id),
    CONSTRAINT fk_link_proposal_decided_by FOREIGN KEY (decided_by) REFERENCES app_user (user_id),
    INDEX ix_link_proposal_status (status, proposed_at),
    INDEX ix_link_proposal_item (item_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- link_method: PRODUCT ①제품코드 / REP ②-1 대표코드 / PACK_OK ②-2 업체명 일치 / PACK_CHECK ②-2 확인 필요
--              / NONE ③연결 없음 / MANUAL 승인으로 바뀜(자동 연결을 다시 돌려도 덮어쓰지 않음)
CREATE TABLE item_link (
    link_id      BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    item_id      BIGINT       NOT NULL,
    version_id   BIGINT       NOT NULL,                     -- 판정한 판
    ins_code     CHAR(9)      NULL,
    link_method  VARCHAR(12)  NOT NULL,
    rep_code     VARCHAR(13)  NULL,
    item_seq     VARCHAR(9)   NULL,
    is_current   BOOLEAN      NOT NULL DEFAULT TRUE,        -- 지금 쓰는 연결(품목당 하나, 서비스가 지킴)
    retired_at   DATETIME     NULL,
    proposal_id  BIGINT       NULL,                         -- 승인으로 생겼으면 그 제안
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_item_link_method CHECK (link_method IN ('PRODUCT', 'REP', 'PACK_OK', 'PACK_CHECK', 'NONE', 'MANUAL')),
    CONSTRAINT fk_item_link_item FOREIGN KEY (item_id) REFERENCES hospital_item (item_id),
    CONSTRAINT fk_item_link_version FOREIGN KEY (version_id) REFERENCES std_code_version (version_id),
    CONSTRAINT fk_item_link_proposal FOREIGN KEY (proposal_id) REFERENCES link_proposal (proposal_id),
    INDEX ix_item_link_current (item_id, is_current)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
