package kr.medicode.stdcode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 판 관리 화면의 판 한 줄. jobStatus 는 마지막 적재 작업 상태(STARTED, COMPLETED, FAILED 등, 작업이 없으면 null). */
public record StdVersionView(long versionId, LocalDate baseDate, String fileName, int rowCount, int skippedCount,
                             boolean current, LocalDateTime loadedAt, String loadedBy, String jobStatus) {

    public boolean loading() {
        return "STARTING".equals(jobStatus) || "STARTED".equals(jobStatus);
    }

    public boolean failed() {
        return jobStatus != null && !loading() && !"COMPLETED".equals(jobStatus);
    }

    StdVersionView withJobStatus(String status) {
        return new StdVersionView(versionId, baseDate, fileName, rowCount, skippedCount, current, loadedAt, loadedBy, status);
    }

    /** 적재가 끝난 판만 현재 판으로 고를 수 있다. */
    public boolean selectable() {
        return !current && "COMPLETED".equals(jobStatus);
    }
}
