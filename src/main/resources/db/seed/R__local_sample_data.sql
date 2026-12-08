-- 연습 데이터(local 프로필에서만 적용, 자동 시험·CI에서는 쓰지 않는다)
--
-- 규칙
--   * 화면을 만들며 눈으로 확인할 "가짜" 데이터만 넣는다. 테이블 구조 변경(CREATE/ALTER)은 db/migration 에 둔다.
--   * 실제 병원 자료·직원 이름·심평원 원본을 넣지 않는다(저장소에 올라간다). 실제 자료는 화면의 적재 기능으로 넣는다.
--   * 여러 번 실행돼도 같은 결과가 되게 쓴다. 예) INSERT IGNORE ... 또는 DELETE 후 INSERT
--   * R__ 파일은 내용이 바뀔 때마다 다시 실행된다. 기능별로 R__local_기능.sql 파일을 따로 만든다.
--   * 시연 계정은 여기서 만들지 않는다(.env 의 DEMO_PASSWORD 로 앱이 만든다).
--
-- 예)
-- INSERT IGNORE INTO item (item_code, item_name) VALUES ('TEST0001', '연습용 품목');

SELECT 1;
