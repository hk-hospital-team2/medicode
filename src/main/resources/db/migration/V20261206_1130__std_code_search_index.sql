-- 표준코드 이름 검색을 빠르게(MDC-005). 31만 행에서 제품명·업체명 일부 검색이 약 3.7초 → 0.1초.
-- search_text: 제품명 + 업체명 + 정리한 업체명을 한 열로 모아 인덱스만 읽고 거른다(LIKE '%…%').
-- is_ended: 취소·양도양수 종료 코드. 목록에서 쓰는 코드를 먼저 보여 주고, 인덱스 순서대로 100건만 읽게 한다.
-- 둘 다 DB가 계산하는 열이라 적재할 때 넣지 않는다.

ALTER TABLE std_code
    ADD COLUMN search_text VARCHAR(502)
        AS (CONCAT_WS(' ', product_name, company, company_norm)) PERSISTENT,
    ADD COLUMN is_ended BOOLEAN
        AS (cancel_date IS NOT NULL OR transfer_end_date IS NOT NULL) PERSISTENT,
    ADD INDEX ix_std_search (version_id, is_ended, search_text);
