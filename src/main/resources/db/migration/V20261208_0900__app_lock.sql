-- 자동 연결(LinkAutoService.run)과 승인(ProposalService.approve)이 거의 같은 때 돌면, 자동 연결은 승인 전 모습을 읽고
-- 같은 품목에 지금 연결을 또 넣으려다 uk_item_link_current 에 걸려 500 + 1,803건 전체 롤백이 났다.
-- 둘 다 시작할 때 이 행을 SELECT … FOR UPDATE 로 잡아 차례로 돌게 한다. 트랜잭션이 끝나면 풀린다(DB 하나라 서버가 여럿이어도 된다).
CREATE TABLE app_lock (
    name VARCHAR(40) NOT NULL PRIMARY KEY
);
INSERT INTO app_lock (name) VALUES ('item_link');
