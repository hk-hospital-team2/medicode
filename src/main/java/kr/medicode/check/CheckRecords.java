package kr.medicode.check;

import java.time.LocalDate;
import java.util.Map;

/** 점검(MDC-013~016)에서 DB와 주고받는 행들. MyBatis가 열 이름으로 생성자를 고른다. */
public final class CheckRecords {

    private CheckRecords() {
    }

    /** 점검 기준 표준코드 판 */
    public record Version(Long versionId, LocalDate baseDate) {
    }

    /**
     * 점검할 원내 품목 하나. code 는 지금 쓰는 9자리 보험코드: 지금 연결이 있으면(연결 없음 제외) 그 코드, 없으면 병원 내역서 값.
     * noticeDate·noticeNo 는 처음 나온 공고, insCodeRaw·candCodes 는 가장 늦게 올린 공고 행의 원본 값과 입찰 후보.
     */
    public record Subject(Long itemId, String hospCode, String code, String spec, LocalDate noticeDate, String noticeNo,
                          String insCodeRaw, String candCodes, String bidGroup) {
    }

    /** 공고 행 하나의 '표준코드' 열 값(CHK-006). code 는 9자리로 맞춘 값, 아니면 원본 그대로(빈칸이면 null) */
    public record BidCode(Long itemId, String noticeNo, LocalDate postedDate, String code) {
    }

    /** 표준코드 한 행. via 는 품목 코드와 맞은 자리(P 제품코드 / R 대표코드 가운데 / S 포장코드 가운데) */
    public record StdRow(Long itemId, String via, String stdCode, String repCode, String productCode, String itemSeq,
                         String company, String companyNorm, String productName, String spec, LocalDate cancelDate,
                         LocalDate transferEndDate, String specialClass) {

        String std9() {
            return stdCode != null && stdCode.length() == 13 ? stdCode.substring(3, 12) : "";
        }
    }

    /** 이미 있는 검토 대상 */
    public record Existing(Long resultId, String ruleId, Long itemId, String groupKey, String causeValue,
                           String runState, String status) {
    }

    /**
     * 이번 점검에서 나온 검토 대상 하나. groupKey 는 CHK-005만 쓰고 나머지는 빈 값.
     * mfdsNoticeId 는 식약처 규칙(EXT-001·002)에서 근거가 된 공지(가장 최근 것), 그 밖은 null.
     */
    public record Finding(String ruleId, long itemId, String groupKey, String causeValue, Map<String, Object> detail,
                          String priorityFlag, Long mfdsNoticeId) {

        public Finding(String ruleId, long itemId, String groupKey, String causeValue, Map<String, Object> detail,
                       String priorityFlag) {
            this(ruleId, itemId, groupKey, causeValue, detail, priorityFlag, null);
        }

        String key() {
            return ruleId + "|" + itemId + "|" + groupKey;
        }
    }
}
