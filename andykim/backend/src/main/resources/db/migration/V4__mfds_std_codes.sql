-- 식약처 회수 API의 STD_CD에는 포장별 표준코드가 쉼표로 여러 개 들어온다 (예: 8800648004406,8800648004413,...).
-- 2026-12-05 실제 응답에서 최대 195자를 확인해 칸을 넓힌다. (권한은 기존 테이블이라 V3 그대로)
ALTER TABLE mfds_notice MODIFY std_code TEXT;
ALTER TABLE mfds_notice MODIFY item_seq VARCHAR(100);
ALTER TABLE mfds_notice MODIFY notice_date VARCHAR(40);
