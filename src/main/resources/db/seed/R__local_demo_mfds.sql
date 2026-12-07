-- 발판 데이터: 식약처 공급중단 보고 시연용 가짜 행(WBS 4.6, MDC-027). local 프로필에서만 적용된다.
-- * 모두 지어낸 값이다. 보고번호는 DEMO-S 로 시작하고 업체·품목 이름은 '시연'으로 시작한다. 받은 실제 응답이 아니다.
-- * 표준코드가 시연용 가짜 판의 DEMO01·DEMO02 품목(990000101·990000102)과 같아, 화면의 [지금 대조]를 누르면 EXT-001 2건이 생긴다.
--   세 번째 보고는 어느 원내 품목과도 걸리지 않는다.
-- * 여러 번 돌아도 같다(INSERT IGNORE, 고유 키: source·notice_key).

INSERT IGNORE INTO mfds_notice (source, notice_key, item_seq, std_code, product_name, company, reason, report_date, raw_json)
VALUES
    ('SUPPLY', 'DEMO-S001', '202390001', '8809900001011', '시연정A 10밀리그램', '시연제약', '시연용: 원료 수급 문제',
     '2026-12-01', '{"demo":true,"SUSPEND_REPORT_SEQ":"DEMO-S001","ITEM_NAME":"시연정A 10밀리그램","ENTP_NAME":"시연제약","EDI_CODE":"8809900001011","ITEM_SEQ":"202390001","SUSPEND_DATE":"20261201","SUSPEND_REASON":"시연용: 원료 수급 문제","REPORT_DATE":"20261201"}'),
    ('SUPPLY', 'DEMO-S002', '202390002', '8809900001021', '시연정B 20밀리그램', '시연제약', '시연용: 생산 라인 점검',
     '2026-12-03', '{"demo":true,"SUSPEND_REPORT_SEQ":"DEMO-S002","ITEM_NAME":"시연정B 20밀리그램","ENTP_NAME":"시연제약","EDI_CODE":"8809900001021","ITEM_SEQ":"202390002","SUSPEND_DATE":"20261203","SUSPEND_REASON":"시연용: 생산 라인 점검","REPORT_DATE":"20261203"}'),
    ('SUPPLY', 'DEMO-S003', '202399999', '8809900009999', '시연주Z 1그램', '시연제약', '시연용: 원내 품목과 걸리지 않는 보고',
     '2026-12-04', '{"demo":true,"SUSPEND_REPORT_SEQ":"DEMO-S003","ITEM_NAME":"시연주Z 1그램","ENTP_NAME":"시연제약","EDI_CODE":"8809900009999","ITEM_SEQ":"202399999","SUSPEND_DATE":"20261204","SUSPEND_REASON":"시연용: 원내 품목과 걸리지 않는 보고","REPORT_DATE":"20261204"}');
