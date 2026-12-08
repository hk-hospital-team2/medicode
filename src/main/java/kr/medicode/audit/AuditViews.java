package kr.medicode.audit;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 이력·작업 기록 화면(SCR-10)과 API에 쓰는 값 */
public final class AuditViews {

    private AuditViews() {
    }

    /** 감사 이력 작업 이름(영문 코드) → 화면 이름. 목록에 없는 코드는 코드 그대로 보여 준다. */
    public static final Map<String, String> ACTIONS = Map.ofEntries(
            Map.entry("LOGIN", "로그인"),
            Map.entry("LOGIN_FAIL", "로그인 실패"),
            Map.entry("ACCESS_DENIED", "권한 거부"),
            Map.entry("STD_LOAD_START", "표준코드 적재 시작"),
            Map.entry("STD_LOAD_DONE", "표준코드 적재 끝"),
            Map.entry("STD_LOAD_FAIL", "표준코드 적재 실패"),
            Map.entry("STD_LOAD_RERUN", "표준코드 적재 다시 실행"),
            Map.entry("STD_SET_CURRENT", "현재 판 바꿈"),
            Map.entry("STD_COMPARE", "판 비교"),
            Map.entry("BID_UPLOAD", "공고 올림"),
            Map.entry("BID_MERGE", "공고 병합"),
            Map.entry("LINK_AUTO", "자동 연결"),
            Map.entry("CHECK_RUN", "점검 실행"),
            Map.entry("CHECK_HANDLE", "점검 결과 처리"),
            Map.entry("PROPOSAL_CREATE", "연결 변경 제안"),
            Map.entry("PROPOSAL_APPROVE", "제안 승인"),
            Map.entry("PROPOSAL_REJECT", "제안 반려"),
            Map.entry("PROPOSAL_PRECHECK_FAIL", "승인 전 확인 실패"),
            Map.entry("MAKER_CHANGE_UPLOAD", "제조사 변경 안내 올림"),
            Map.entry("MAKER_CHANGE_JUDGE", "제조사 변경 판정"),
            Map.entry("MFDS_COLLECT", "식약처 수집"),
            Map.entry("MFDS_COLLECT_FAIL", "식약처 수집 실패"),
            Map.entry("MFDS_MATCH", "식약처 다시 대조"),
            Map.entry("SETTING_CHANGE", "설정 바꿈"),
            Map.entry("ACCOUNT_UNLOCK", "계정 잠금 풀기"),
            Map.entry("PAY_LOOKUP", "급여 여부 조회"),
            Map.entry("CSV_EXPORT", "CSV 내보내기"));

    public static String actionLabel(String action) {
        return action == null ? "" : ACTIONS.getOrDefault(action, action);
    }

    public static String roleLabel(String role) {
        if (role == null) {
            return "";
        }
        return switch (role) {
            case "STAFF" -> "담당자";
            case "APPROVER" -> "승인자";
            case "ADMIN" -> "관리자";
            default -> role;
        };
    }

    /** 감사 이력 한 줄(audit_log) */
    public record LogRow(long auditId, LocalDateTime occurredAt, String actorLogin, String actorRole, String action,
                         String targetType, String targetId, String detail, String clientIp) {

        public String actionLabel() {
            return AuditViews.actionLabel(action);
        }

        public String roleLabel() {
            return AuditViews.roleLabel(actorRole);
        }

        /** 실패·거부처럼 눈에 띄어야 하는 작업 */
        public boolean warn() {
            return action != null && (action.endsWith("_FAIL") || action.equals("ACCESS_DENIED"));
        }
    }

    /** 조회 조건. 빈 값은 조건 없음 */
    public record LogFilter(String user, String action, LocalDate from, LocalDate to, String target) {
    }

    /** 감사 이력 한 쪽 */
    public record LogPage(LogFilter filter, List<LogRow> rows, long total, int page, int size) {

        public int totalPages() {
            return (int) Math.max(1, (total + size - 1) / size);
        }

        public boolean hasPrev() {
            return page > 1;
        }

        public boolean hasNext() {
            return page < totalPages();
        }
    }

    /**
     * 작업 기록 한 줄: 표준코드 적재(Spring Batch), 점검 실행(check_run), 식약처 수집(mfds_fetch).
     * ok 가 null 이면 아직 도는 중. rerunRef 는 [다시 실행](HIST-004) 대상일 때만 값이 있다
     * (표준코드 적재: 끝나지 않은 마지막 실행의 판 번호, 식약처 수집: 실패한 가장 최근 수집 번호).
     */
    public record JobRow(String kind, String detail, LocalDateTime startedAt, LocalDateTime finishedAt, Boolean ok,
                         String summary, String actor, Long rerunRef) {

        /** 기록에는 '실행 중'인데 실제로 돌지 않는 적재(앱이 도중에 꺼짐)를 중단으로 보여 준다 */
        public JobRow interrupted() {
            return new JobRow(kind, detail, startedAt, finishedAt, false, "앱이 적재 도중 꺼져 멈췄습니다. [다시 실행]으로 이어서 넣습니다.",
                    actor, rerunRef);
        }

        public boolean rerunnable() {
            return rerunRef != null && ok != null && !ok;
        }

        public String kindLabel() {
            return switch (kind) {
                case "STD_LOAD" -> "표준코드 적재";
                case "CHECK_RUN" -> "점검 실행";
                case "MFDS_FETCH" -> "식약처 수집";
                default -> kind;
            };
        }

        public String stateLabel() {
            return ok == null ? "실행 중" : (ok ? "성공" : "실패");
        }
    }
}
