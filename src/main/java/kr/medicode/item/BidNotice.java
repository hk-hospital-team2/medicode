package kr.medicode.item;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 올린 입찰 공고 한 건(bid_notice).
 * kind: REGULAR 정기 본공고, EXIT 정기 퇴장방지, REBID 재입찰(본공고 일부), ADD 추가(수시) 공고.
 */
public record BidNotice(long noticeId, String noticeNo, LocalDate postedDate, String kind, String formType, int bidYear,
                        String fileName, int rowCount, int errorCount, LocalDateTime uploadedAt, String uploadedBy) {

    public String kindLabel() {
        return BidNotice.kindLabel(kind);
    }

    public String formLabel() {
        return BidExcelReader.REGULAR.equals(formType) ? "정기형" : "수시형";
    }

    public static String kindLabel(String kind) {
        return switch (kind) {
            case "REGULAR" -> "정기 본공고";
            case "EXIT" -> "정기 퇴장방지";
            case "REBID" -> "재입찰";
            case "ADD" -> "추가 공고";
            default -> kind;
        };
    }
}
