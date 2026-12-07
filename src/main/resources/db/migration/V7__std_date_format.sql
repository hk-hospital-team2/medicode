-- 심평원 CSV 날짜 칸을 yyyy-MM-dd 한 가지로 맞춘다 (팀 시험 StdCsvFormatTests와 같은 규칙).
-- 2025-10-31판 원본에 '20111131'처럼 없는 날짜(11월 31일)가 8자리로 들어 있던 5행을 그 달 마지막 날로 고친다.
-- 앞으로 적재하는 파일은 StdCsvLoader가 Texts.normDate로 같은 규칙을 적용한다. 9999로 시작하는 '종료 없음' 값은 그대로 둔다.
UPDATE std_code
SET cancel_date = DATE_FORMAT(LEAST(
        LAST_DAY(STR_TO_DATE(CONCAT(LEFT(cancel_date, 6), '01'), '%Y%m%d')),
        DATE_ADD(STR_TO_DATE(CONCAT(LEFT(cancel_date, 6), '01'), '%Y%m%d'), INTERVAL CAST(RIGHT(cancel_date, 2) AS UNSIGNED) - 1 DAY)), '%Y-%m-%d')
WHERE cancel_date REGEXP '^[0-9]{6}(0[1-9]|[12][0-9]|3[01])$' AND SUBSTRING(cancel_date, 5, 2) BETWEEN '01' AND '12' AND cancel_date NOT LIKE '9999%';

UPDATE std_code
SET transfer_start = DATE_FORMAT(LEAST(
        LAST_DAY(STR_TO_DATE(CONCAT(LEFT(transfer_start, 6), '01'), '%Y%m%d')),
        DATE_ADD(STR_TO_DATE(CONCAT(LEFT(transfer_start, 6), '01'), '%Y%m%d'), INTERVAL CAST(RIGHT(transfer_start, 2) AS UNSIGNED) - 1 DAY)), '%Y-%m-%d')
WHERE transfer_start REGEXP '^[0-9]{6}(0[1-9]|[12][0-9]|3[01])$' AND SUBSTRING(transfer_start, 5, 2) BETWEEN '01' AND '12' AND transfer_start NOT LIKE '9999%';

UPDATE std_code
SET transfer_end = DATE_FORMAT(LEAST(
        LAST_DAY(STR_TO_DATE(CONCAT(LEFT(transfer_end, 6), '01'), '%Y%m%d')),
        DATE_ADD(STR_TO_DATE(CONCAT(LEFT(transfer_end, 6), '01'), '%Y%m%d'), INTERVAL CAST(RIGHT(transfer_end, 2) AS UNSIGNED) - 1 DAY)), '%Y-%m-%d')
WHERE transfer_end REGEXP '^[0-9]{6}(0[1-9]|[12][0-9]|3[01])$' AND SUBSTRING(transfer_end, 5, 2) BETWEEN '01' AND '12' AND transfer_end NOT LIKE '9999%';
