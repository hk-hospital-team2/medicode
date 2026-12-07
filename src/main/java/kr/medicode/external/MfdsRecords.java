package kr.medicode.external;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 식약처 수집(MDC-027)에서 주고받는 값들. */
public final class MfdsRecords {

    private MfdsRecords() {
    }

    /** 공급중단 보고 한 건. key 는 보고번호(SUSPEND_REPORT_SEQ), rawJson 은 받은 원문 그대로 */
    public record Notice(String key, String itemSeq, String stdCode, String productName, String company, String reason,
                         LocalDate reportDate, String rawJson) {
    }

    /** 응답 한 쪽: 전체 건수, 저장할 보고, 건너뛴 행(보고번호 없음·취하·삭제) */
    public record Page(int totalCount, List<Notice> notices, int skipped) {
    }

    /** 원내 품목과 걸린 공급중단 보고. basis 는 STD(표준코드로 맞음) / SEQ(품목기준코드로 맞음) */
    public record Match(Long itemId, Long noticeId, String noticeKey, String rawJson, String basis) {
    }

    /** 보고 한 칸(EDI_CODE)에서 풀어낸 코드: 13자리 표준코드, 9자리 품목기준코드 모양 값 */
    public record Codes(java.util.List<String> std13, java.util.List<String> seq9) {
    }

    /** 원내 품목의 지금 9자리 보험코드 */
    public record ItemCode(Long itemId, String code) {
    }

    /** 대조할 저장된 보고 */
    public record NoticeRaw(Long noticeId, String noticeKey, String rawJson) {
    }

    /** 현재 판의 표준코드 행에서 대조에 쓰는 값 */
    public record StdRef(String stdCode, String productCode, String rep9, String itemSeq) {
    }

    /** 수집 한 번의 결과 */
    public record CollectResult(int fetched, int inserted, int alreadyIn, int skipped, int matched, long runId,
                                int newCnt, int keepCnt, int reopenCnt, int resolvedCnt) {
    }

    /** EXT-005 수집 상태. lastSuccessAt 은 마지막으로 끝까지 성공한 수집(없으면 null) */
    public record Status(boolean keyConfigured, LocalDateTime lastSuccessAt, int noticeCount, int matchedItems) {
    }

    /** 화면 목록 한 줄 */
    public record NoticeRow(String noticeKey, String productName, String company, String stdCode, LocalDate reportDate,
                            String reason, int matchedItems) {
    }
}
