package kr.medicode.check;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

/** 점검 결과 화면(SCR-07)에 보여 줄 행들과 화면 말. */
public final class CheckViews {

    private CheckViews() {
    }

    /** 규칙 탭 하나: 검토 대상(해소 제외) 수, 그중 미처리, 우선 검토. 그룹으로 세는 규칙은 그룹 수 */
    public record RuleTab(String ruleId, String name, String priority, boolean countByGroup, long active, long openCount,
                          long urgent) {
    }

    /** 검토 대상 한 줄(DB). 상세 값은 detailJson, 화면에는 {@link ResultItem} 으로 읽어서 준다. note·처리자·처리 시각은 마지막 처리(재발하면 이전 처리) */
    public record ResultRow(Long resultId, String ruleId, Long itemId, String groupKey, String causeValue,
                            String detailJson, String priorityFlag, String runState, String status, String hospCode,
                            String ingredient, String spec, String bidGroup, LocalDate baseDate, boolean demo,
                            String note, String handledByName, LocalDateTime handledAt) {

        /** 아직 처리할 수 있는 대상(미처리이고 해소되지 않음). 처리는 review 패키지(MDC-020) */
        public boolean handleable() {
            return "OPEN".equals(status) && !"RESOLVED".equals(runState);
        }

        public String flagLabel() {
            return flagLabel(priorityFlag);
        }

        public String stateLabel() {
            return switch (runState) {
                case "NEW" -> "신규";
                case "KEEP" -> "유지";
                case "REOPEN" -> "재발";
                case "RESOLVED" -> "해소";
                default -> runState;
            };
        }

        public String statusLabel() {
            return switch (status) {
                case "OPEN" -> "미처리";
                case "DONE" -> "조치 완료";
                case "EXCEPT" -> "정상(예외)";
                default -> status;
            };
        }

        public static String flagLabel(String flag) {
            if (flag == null) {
                return "";
            }
            return switch (flag) {
                case "URGENT" -> "우선 검토";
                case "SWITCHING" -> "전환 중";
                case "AFTER" -> "공고 후";
                case "INFO" -> "참고";
                default -> flag;
            };
        }
    }

    /** 화면 한 줄: 검토 대상과 읽은 상세 값(취소일·양도양수 종료일·후속 코드 등) */
    public record ResultItem(ResultRow row, Map<String, Object> detail) {
    }

    /** 최근 점검 한 번 */
    public record RunView(Long runId, String triggerType, LocalDateTime startedAt, LocalDateTime finishedAt,
                          LocalDate baseDate, int newCnt, int keepCnt, int reopenCnt, int resolvedCnt) {
    }
}
