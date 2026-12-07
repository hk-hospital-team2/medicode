-- 감사 이력에 접속 IP를 남긴다 (MDC-022 근거: 과업지시서 접속기록 이력 관리 — 계정·일시·IP·수행업무).
-- 기존 테이블에 열만 더하므로 앱 계정 권한(SELECT·INSERT)은 V3 그대로다.
ALTER TABLE audit_log ADD COLUMN ip VARCHAR(45) AFTER role_label;
