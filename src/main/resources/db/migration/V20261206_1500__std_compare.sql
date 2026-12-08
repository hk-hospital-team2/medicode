-- 판 비교(MDC-004)
-- ① 업체명 변경 중 (주)·주식회사 같은 표기만 바뀐 것을 빼고 센 값.
--    2025-10-31 → 2026-08-31 업체명 변경 11,488건 중 표기 차이를 빼면 1,222건이라 따로 보여 준다.
ALTER TABLE std_compare
    ADD COLUMN company_norm_changed INT NOT NULL DEFAULT 0 AFTER company_changed;

-- ② 비교에 쓰는 열만 담은 인덱스. 31만 행 두 판을 맞출 때 원본 줄(raw_line)이 든 행 전체를 읽지 않게 한다.
--    실제 두 판 비교 13.6초 → 약 2초(I-15).
ALTER TABLE std_code
    ADD INDEX ix_std_compare (version_id, std_code, cancel_date, transfer_end_date, company, company_norm);
