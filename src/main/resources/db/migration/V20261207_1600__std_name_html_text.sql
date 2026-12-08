-- 표준코드 제품명의 HTML 문자 정리(MDC-005). 심평원 원본 제품명에 &nbsp;·&gt; 가 글자로 들어 있어 검색 화면에 그대로 보였다.
-- 앞으로 적재하는 판은 StdCsvFormat.htmlText 가 바꾸고, 이미 적재한 판은 여기서 같은 규칙으로 고친다. 원본 줄(raw_line)은 그대로 둔다.
UPDATE std_code
   SET product_name = TRIM(REGEXP_REPLACE(
           REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(product_name,
               '&nbsp;', ' '), '&gt;', '>'), '&lt;', '<'), '&quot;', '"'), '&#39;', ''''), '&amp;', '&'),
           '[[:space:]]{2,}', ' '))
 WHERE product_name LIKE '%&%;%';
