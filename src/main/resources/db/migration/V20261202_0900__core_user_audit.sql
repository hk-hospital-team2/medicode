-- 기반: 사용자와 감사 이력(MDC-001, MDC-002, MDC-022)
-- 역할: STAFF(담당자·약무정보), APPROVER(승인자·약제부 책임), ADMIN(관리자·전산팀)

CREATE TABLE app_user (
    user_id        BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    login_id       VARCHAR(50)  NOT NULL UNIQUE,
    display_name   VARCHAR(50)  NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    enabled        BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_count   INT          NOT NULL DEFAULT 0,
    locked_until   DATETIME     NULL,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_app_user_role CHECK (role IN ('STAFF', 'APPROVER', 'ADMIN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 감사 이력: 추가만 한다. 수정·삭제 화면·API를 두지 않고, 아래 트리거로 DB에서도 막는다.
CREATE TABLE audit_log (
    audit_id     BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    occurred_at  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    actor_login  VARCHAR(50)  NULL,
    actor_role   VARCHAR(20)  NULL,
    action       VARCHAR(50)  NOT NULL,
    target_type  VARCHAR(50)  NULL,
    target_id    VARCHAR(100) NULL,
    detail       TEXT         NULL,
    client_ip    VARCHAR(45)  NULL,
    INDEX ix_audit_target (target_type, target_id),
    INDEX ix_audit_time (occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 감사 이력 보호: 누가 실행하든(앱 계정·관리 계정) UPDATE·DELETE는 오류로 거절한다.
-- MariaDB 11.8에는 '특정 표만 수정 금지(DENY)' 권한이 없어서 트리거로 막는다.
-- TRUNCATE·DROP은 앱 계정에 권한이 없어 막힌다(docker/mariadb/init/01-app-user.sh).
CREATE TRIGGER trg_audit_log_no_update BEFORE UPDATE ON audit_log FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is append-only: UPDATE is not allowed';

CREATE TRIGGER trg_audit_log_no_delete BEFORE DELETE ON audit_log FOR EACH ROW
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is append-only: DELETE is not allowed';
