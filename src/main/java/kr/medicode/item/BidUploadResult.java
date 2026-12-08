package kr.medicode.item;

import java.time.LocalDate;
import java.util.List;

/** 내역서 올리기 결과(BID-002). errors 는 오류 행 전부(행 번호·원내코드·원인). */
public record BidUploadResult(long noticeId, String noticeNo, LocalDate postedDate, String kind, String formType,
                              int rowCount, int errorCount, int missingInsCode, List<RowError> errors) {

    public record RowError(int rowNo, String hospCode, String reason) {
    }

    public String kindLabel() {
        return BidNotice.kindLabel(kind);
    }
}
