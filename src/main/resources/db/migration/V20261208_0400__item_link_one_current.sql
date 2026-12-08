-- 품목마다 지금 쓰는 연결은 하나(V20261206_0114 의 "품목당 하나, 서비스가 지킴").
-- 자동 연결과 승인이 거의 같은 때 돌면 둘 다 '지난 것 내리고 새것 넣기'를 해 지금 연결이 두 개가 될 수 있다.
-- 지금 연결일 때만 item_id 를 갖는 계산 열에 UNIQUE 를 걸어 DB가 막는다(지난 연결은 NULL 이라 몇 건이든 된다).
ALTER TABLE item_link
    ADD COLUMN current_item_id BIGINT AS (CASE WHEN is_current THEN item_id END) PERSISTENT,
    ADD CONSTRAINT uk_item_link_current UNIQUE (current_item_id);
