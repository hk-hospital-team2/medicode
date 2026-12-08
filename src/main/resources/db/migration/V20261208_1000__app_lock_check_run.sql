-- 점검 실행(CheckService.run)과 식약처 대조 기록(CheckService.record)이 겹치면 같은 결과를 둘 다 새로 넣으려다
-- uk_check_result 에 걸려 500(승인 중이면 승인까지 롤백)이 났다. 둘 다 시작할 때 이 행을 잡아 차례로 돌게 한다.
-- 잠그는 순서는 늘 item_link → check_run(승인이 연결을 바꾼 뒤 점검을 돌린다).
INSERT INTO app_lock (name) VALUES ('check_run');
