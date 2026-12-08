-- 대체 후보(/links/alternatives)가 원본 줄(raw_line)을 LIKE '%…%' 로 현재 판 전체(31만 행)를 훑어 3초 넘게 걸렸다.
-- 13번째 칸 일반명코드(주성분코드 9자리)를 DB가 계산해 두고 색인한다. 따옴표로 싼 칸("…, …")도 칸 하나로 센다.
-- 9자리가 아니면 NULL(AlternativeService.gnl 과 같은 기준). 적재 INSERT 열 목록에는 넣지 않는다.
ALTER TABLE std_code
    ADD COLUMN gnl_code CHAR(9) AS (
        CASE WHEN CHAR_LENGTH(TRIM(REGEXP_REPLACE(
                REGEXP_SUBSTR(raw_line, '^(?:(?:"(?:[^"]|"")*"|[^,"]*),){12}[^,]*'), '^.*,', ''))) = 9
             THEN TRIM(REGEXP_REPLACE(
                REGEXP_SUBSTR(raw_line, '^(?:(?:"(?:[^"]|"")*"|[^,"]*),){12}[^,]*'), '^.*,', '')) END) PERSISTENT,
    ADD INDEX ix_std_gnl (version_id, gnl_code);
