-- 업체명 정리 규칙 보완(MDC-010, 이슈 I-19): 쉼표·붙임표(-)도 지우고 영문은 소문자로.
-- 이미 적재한 판의 company_norm 을 새 규칙으로 고친다(앞 규칙의 결과에서 쉼표·붙임표만 더 지우면 새 규칙과 같다).
-- 대소문자를 가리지 않는 정렬이라 BINARY 로 비교한다.
UPDATE std_code
   SET company_norm = NULLIF(LOWER(REPLACE(REPLACE(company_norm, ',', ''), '-', '')), '')
 WHERE company_norm IS NOT NULL
   AND (company_norm LIKE '%,%' OR company_norm LIKE '%-%' OR BINARY company_norm <> BINARY LOWER(company_norm));
