-- 자동 연결 ②-2 업체명 비교(MDC-010)에 쓸 병원 쪽 업체명.
-- 정기형은 입찰 후보(입찰선정회사1~5·제품코드1~5) 중 제품코드가 '표준코드' 열 9자리와 같은 회사, 수시형은 '제약회사' 열.
-- 원내 품목은 병합 때 보험코드와 같은 공고 행의 값을 함께 가져온다.
ALTER TABLE bid_item
    ADD COLUMN company VARCHAR(100) NULL AFTER cand_codes;

ALTER TABLE hospital_item
    ADD COLUMN company VARCHAR(100) NULL AFTER bid_group;
