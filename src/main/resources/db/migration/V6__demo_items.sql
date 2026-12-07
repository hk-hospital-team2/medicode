-- 시연용 가상 품목 구분값 (MDC-013 CHK-002 · MDC-018 CHK-010 · MDC-028 ⑥).
-- 일산 데이터에는 CHK-002·CHK-010에 걸리는 품목이 없어 가상 품목으로 시연한다.
-- 가상 품목은 원내코드가 ZDEMO-로 시작하고 demo = 1이며, 화면에 '시연용 데이터'로 표시한다.
-- 공고를 다시 병합해도 가상 품목은 지우지 않는다 (설정 화면에서 넣고 뺀다).
-- 기존 테이블에 열만 더하므로 앱 계정 권한은 V3 그대로다.
ALTER TABLE hosp_item ADD COLUMN demo TINYINT(1) NOT NULL DEFAULT 0 AFTER appear_count;
