package kr.medicode.stdcode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 판 관리 화면의 판 한 줄. jobStatus 는 마지막 적재 작업 상태(STARTED, COMPLETED, FAILED 등, 작업이 없으면 null).
 * 기록에는 '적재 중'인데 이 앱이 돌리고 있지 않으면 {@link #INTERRUPTED}(앱이 적재 도중 꺼짐)로 바꿔 보여 준다.
 */
public record StdVersionView(long versionId, LocalDate baseDate, String fileName, int rowCount, int skippedCount,
                             boolean current, LocalDateTime loadedAt, String loadedBy, String jobStatus) {

    /** Spring Batch 상태가 아니라 화면용 표시: 기록은 STARTED 인데 실제로는 돌지 않는 작업 */
    public static final String INTERRUPTED = "INTERRUPTED";

    public boolean loading() {
        return "STARTING".equals(jobStatus) || "STARTED".equals(jobStatus);
    }

    public boolean failed() {
        return jobStatus != null && !loading() && !"COMPLETED".equals(jobStatus);
    }

    /**
     * 적재가 끝나지 않았고 지금 돌고 있지도 않은 판: [다시 실행](HIST-004)을 보여 준다.
     * 작업 기록이 없는데 행이 있는 판(시연용 발판 SQL로 넣은 판)은 다시 실행할 것이 없다.
     */
    public boolean rerunnable() {
        return failed() || (jobStatus == null && rowCount == 0);
    }

    public String statusLabel() {
        if (jobStatus == null) {
            return "작업 기록 없음";
        }
        return switch (jobStatus) {
            case "COMPLETED" -> "완료";
            case "STARTING", "STARTED" -> "적재 중";
            case INTERRUPTED -> "중단됨(앱이 꺼짐)";
            case "FAILED" -> "실패";
            case "STOPPED" -> "멈춤";
            default -> "실패(" + jobStatus + ")";
        };
    }

    StdVersionView withJobStatus(String status) {
        return new StdVersionView(versionId, baseDate, fileName, rowCount, skippedCount, current, loadedAt, loadedBy, status);
    }

    /** 적재가 끝난 판만 현재 판으로 고를 수 있다. */
    public boolean selectable() {
        return !current && "COMPLETED".equals(jobStatus);
    }
}
