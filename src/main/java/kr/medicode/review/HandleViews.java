package kr.medicode.review;

import java.util.List;

/** 점검 결과 처리(MDC-020, CHECK-005·006)에서 주고받는 값. */
public final class HandleViews {

    private HandleViews() {
    }

    /** CHECK-005 요청: status DONE(조치 완료)·EXCEPT(정상 예외), note 근거(필수, 500자까지) */
    public record HandleRequest(String status, String note) {
    }

    /** 미처리로 되돌리기 요청: reason 사유(필수, 500자까지) */
    public record ReopenRequest(String reason) {
    }

    /** CHECK-006 요청: 고른 검토 대상들에 같은 처리와 근거 */
    public record BulkRequest(List<Long> ids, String status, String note) {
    }

    /** 처리 대상 한 건(DB). 그룹으로 세는 규칙(CHK-005)은 그룹 전체를 함께 처리한다 */
    public record Target(Long resultId, String ruleId, String groupKey, String runState, String status,
                         boolean countByGroup, String hospCode) {

        public boolean handleable() {
            return "OPEN".equals(status) && !"RESOLVED".equals(runState);
        }

        boolean grouped() {
            return countByGroup && groupKey != null && !groupKey.isEmpty();
        }
    }

    /** 처리 결과: 처리한 건수와 건너뛴 건수(이미 처리·해소·없는 대상). handledIds 는 실제로 바뀐 검토 대상 */
    public record HandleResult(String status, int handled, int skipped, List<Long> handledIds) {

        public String statusLabel() {
            return HandleService.label(status);
        }
    }
}
