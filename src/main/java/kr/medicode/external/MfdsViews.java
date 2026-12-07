package kr.medicode.external;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 식약처 수집(MDC-027) 화면·API에 쓰는 값 */
public final class MfdsViews {

    private MfdsViews() {
    }

    /** DB에 저장된 공지 원문 한 줄(대조할 때 다시 읽는다) */
    public record StoredRow(long noticeId, String source, String rawJson) {
    }

    /** 수집 기록 한 줄(mfds_fetch) */
    public record Fetch(long fetchId, String triggerType, LocalDateTime startedAt, LocalDateTime finishedAt, boolean success,
                        Integer supplyTotal, Integer recallTotal, Integer inserted, Integer matchedItems, Long runId,
                        String message, String requestedBy) {

        public String triggerLabel() {
            return "SCHEDULE".equals(triggerType) ? "정한 시각" : "지금 수집";
        }
    }

    /**
     * 수집 상태(EXT-005). enabled 는 인증 키가 있는가. lastSuccess·lastFetch 는 없으면 null.
     * supplyCount·recallCount 는 저장된 공지 수, supplyItems·recallItems 는 해소되지 않은 EXT-001·002 원내 품목 수.
     */
    public record Status(boolean enabled, String schedule, Fetch lastSuccess, Fetch lastFetch, long supplyCount,
                         long recallCount, long supplyItems, long recallItems) {

        public boolean lastFailed() {
            return lastFetch != null && !lastFetch.success();
        }
    }

    /** 한 번 수집한 결과(EXT-004 성공 응답) */
    public record CollectResult(long fetchId, int supplyTotal, int recallTotal, int inserted, int matchedItems,
                                long runId, int newCnt, int keepCnt, int reopenCnt, int resolvedCnt) {
    }

    /** 다시 대조한 결과(저장된 공지로만) */
    public record MatchResult(long runId, int notices, int matchedItems, int newCnt, int keepCnt, int reopenCnt,
                              int resolvedCnt) {
    }

    /** 식약처 탭 목록 한 줄: 공지에 걸린 원내 품목(EXT-001·002, 해소 안 된 것)과 가장 최근 공지 */
    public record Hit(long resultId, String ruleId, long itemId, String hospCode, String ingredient, String spec,
                      String code, String priorityFlag, String runState, String status, boolean demo, String source,
                      LocalDate reportDate, String productName, String company, String reason, Integer noticeCount) {

        public String kindLabel() {
            return "SUPPLY".equals(source) ? "공급중단" : "회수·판매중지";
        }

        public String flagLabel() {
            return "URGENT".equals(priorityFlag) ? "우선 검토" : "참고";
        }

        public String statusLabel() {
            return switch (status) {
                case "DONE" -> "조치 완료";
                case "EXCEPT" -> "정상(예외)";
                default -> "미처리";
            };
        }

        public String stateLabel() {
            return switch (runState) {
                case "NEW" -> "신규";
                case "KEEP" -> "유지";
                case "REOPEN" -> "재발";
                default -> runState;
            };
        }
    }

    /** 탭 목록(최대 건수까지)과 전체 건수 */
    public record HitPage(List<Hit> rows, long total) {
    }
}
