-- 식약처 공지를 처음 저장한 수집(MDC-027 ① 전날과 비교): 수집마다 "이번에 새로 생긴 공지"를 보여 주려고 남긴다.
-- 이미 있던 공지는 저장 시각이 들어가는 수집 기록에 맞춰 채운다(맞는 수집이 없으면 NULL).

ALTER TABLE mfds_notice
    ADD COLUMN first_fetch_id BIGINT NULL AFTER fetched_at,
    ADD CONSTRAINT fk_mfds_notice_fetch FOREIGN KEY (first_fetch_id) REFERENCES mfds_fetch (fetch_id),
    ADD INDEX ix_mfds_notice_fetch (first_fetch_id);

UPDATE mfds_notice n
   SET n.first_fetch_id = (SELECT MIN(f.fetch_id) FROM mfds_fetch f
                            WHERE n.fetched_at BETWEEN f.started_at AND COALESCE(f.finished_at, f.started_at));
