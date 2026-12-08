-- 감사 이력을 행위(action)로 거르고 최근 순으로 보는 조회(이력 화면 거르기, 마지막 수집 성공·실패 시각)를 빠르게(MDC-022).
-- 감사 이력은 지우지 않고 계속 쌓이므로 색인이 없으면 화면을 열 때마다 전체를 훑는다.
CREATE INDEX ix_audit_action_time ON audit_log (action, occurred_at);
