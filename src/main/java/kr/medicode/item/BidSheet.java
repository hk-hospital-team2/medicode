package kr.medicode.item;

import java.util.List;

/**
 * 읽은 내역서. formType 은 REGULAR(정기형: 입찰그룹·후보 제품코드1~5) 또는 ADHOC(수시형: 제품명·제약회사).
 * problems 가 있으면 양식이 맞지 않아 저장하지 않는다.
 */
public record BidSheet(String formType, int headerRowNo, List<BidRow> rows, List<String> problems) {

    public long normalCount() {
        return rows.stream().filter(r -> !r.error()).count();
    }

    public long errorCount() {
        return rows.stream().filter(BidRow::error).count();
    }
}
