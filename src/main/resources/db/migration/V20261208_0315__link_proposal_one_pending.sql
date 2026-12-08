-- 품목마다 승인 대기 제안은 하나(MDC-012, REVIEW-001 409). 서비스가 먼저 찾아보고 넣지만,
-- [제안] 두 번 누르기·두 사람이 동시에 내기처럼 거의 같은 때 들어오면 둘 다 통과해 대기 제안이 두 건 생겼다.
-- 대기 중일 때만 item_id 를 갖는 계산 열에 UNIQUE 를 걸어 DB가 한 번 더 막는다(결재가 끝난 제안은 NULL 이라 몇 건이든 된다).
ALTER TABLE link_proposal
    ADD COLUMN pending_item_id BIGINT AS (CASE WHEN status = 'PENDING' THEN item_id END) PERSISTENT,
    ADD CONSTRAINT uk_link_proposal_pending UNIQUE (pending_item_id);
