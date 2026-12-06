-- 제조사 변경 안내(MDC-021): 안내 파일의 변경 전·후 제약회사를 원본 그대로 남긴다(화면에서 업체가 바뀐 것을 보여 주려고).
ALTER TABLE maker_change
    ADD COLUMN company_new VARCHAR(100) NULL AFTER product_new,
    ADD COLUMN company_old VARCHAR(100) NULL AFTER company_new;
