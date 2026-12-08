package kr.medicode.review;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import kr.medicode.check.CheckRunResult;
import kr.medicode.item.ItemViews.StdInfo;

/** 연결 변경 제안·승인(MDC-012, SCR-06 제안 폼, SCR-08 승인함)에서 주고받는 값. */
public final class ProposalViews {

    private ProposalViews() {
    }

    /** REVIEW-001 요청. sourceResultId 는 출발한 검토 대상(있으면 같은 품목 것이어야 함) */
    public record CreateRequest(Long itemId, String newInsCode, String reason, Long sourceResultId) {
    }

    /** REVIEW-006 요청 */
    public record RejectRequest(String reason) {
    }

    /** 제안 대상 품목과 지금 연결 */
    public record ItemTarget(Long itemId, String hospCode, String insCode, Long linkId, String linkMethod, boolean demo) {
    }

    /** 제안 한 건(DB) */
    public record ProposalRow(Long proposalId, Long itemId, String hospCode, String ingredient, String spec, boolean demo,
                              String oldInsCode, String newInsCode, String reason, Long sourceResultId,
                              String sourceRuleId, String status, Long proposedBy, String proposedByLogin,
                              String proposedByName, LocalDateTime proposedAt, String decidedByName,
                              LocalDateTime decidedAt, String rejectReason, String precheckJson,
                              String precheckBaseDate) {

        public String statusLabel() {
            return switch (status) {
                case "PENDING" -> "승인 대기";
                case "APPROVED" -> "승인";
                case "REJECTED" -> "반려";
                default -> status;
            };
        }

        public boolean pending() {
            return "PENDING".equals(status);
        }
    }

    /** 승인 전 확인 한 가지: FORMAT 9자리 숫자 / IN_VERSION 현재 판에 있음 / ACTIVE 취소·양도양수 종료 아님 */
    public record Check(String key, String label, boolean passed, String detail) {
    }

    /** 승인 전 확인 3가지와 기준 판 */
    public record Precheck(LocalDate baseDate, List<Check> checks) {

        public boolean passed() {
            return !checks.isEmpty() && checks.stream().allMatch(Check::passed);
        }
    }

    /** REVIEW-004 상세: 제안, 승인 전 확인, 새 코드·지금 코드의 심평원 행(점검 엔진 순서로 고름), 본인 제안인지 */
    public record ProposalDetail(ProposalRow proposal, Precheck precheck, List<StdInfo> newStd, List<StdInfo> oldStd,
                                 boolean mine, Ingredient ingredient) {
    }

    /**
     * 이전 코드와 새 코드가 같은 약인지(참고, 승인을 막지 않음). 일반명코드 9자리 = 주성분 4 + 함량 2 + 투여·제형 3.
     * level: SAME 성분·함량·제형 같음 / FORM 성분은 같고 함량·제형 다름 / DIFF 성분 다름 / UNKNOWN 비교할 수 없음
     */
    public record Ingredient(String level, String oldGnl, String newGnl, String detail) {

        public boolean warn() {
            return "FORM".equals(level) || "DIFF".equals(level);
        }
    }

    /** REVIEW-005 승인 결과: 바뀐 연결과 승인 직후 재점검, 재점검 뒤 이 품목에 남은 검토 대상 규칙 */
    public record ApproveResult(long proposalId, long itemId, String hospCode, String oldInsCode, String newInsCode,
                                CheckRunResult run, List<String> remainingRules) {
    }
}
