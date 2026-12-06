-- 설정(Should, MDC-002 ④): 로그인 잠금 횟수·시간, 식약처 수집 시각을 화면에서 바꾼다.
-- 행이 없으면 application.yml 기본값(5회·10분·06:00)을 쓴다. 바꾼 내용은 감사 이력에도 남긴다.

CREATE TABLE app_setting (
    setting_key    VARCHAR(50)   NOT NULL PRIMARY KEY,      -- login.max_fail, login.lock_minutes, mfds.cron
    setting_value  VARCHAR(200)  NOT NULL,
    updated_by     BIGINT        NULL,
    updated_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_app_setting_updated_by FOREIGN KEY (updated_by) REFERENCES app_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
