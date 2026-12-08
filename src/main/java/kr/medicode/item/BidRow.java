package kr.medicode.item;

/**
 * 입찰품목 내역서 한 행(bid_item). 엑셀 행 번호를 함께 둔다.
 * insCodeRaw 는 '표준코드' 열 원본 값, insCode 는 9자리로 맞춘 보험코드(8자리면 앞에 0, 아니면 null).
 * company 는 병원 쪽 업체명: 정기형은 입찰 후보 1번의 제품코드가 보험코드와 같을 때 '입찰선정회사1', 수시형은 '제약회사'(MDC-010 ②-2 비교용, I-19).
 * errorReason 이 있으면 오류 행이라 병합하지 않는다.
 */
public record BidRow(int rowNo, String hospCode, String insCodeRaw, String insCode, String ingredient, String spec,
                     String form, String bidGroup, boolean exitPrevent, String candCodes, String company, String errorReason) {

    /** 모든 행이 오류라 받지 않을 때, 무엇을 고칠지 알 수 있게 앞 몇 행의 원인을 함께 보여 준다(12-08 보안 입력 QA) */
    static java.util.List<String> firstErrors(java.util.List<BidRow> rows) {
        return rows.stream().filter(BidRow::error).limit(5).map(r -> r.rowNo() + "행: " + r.errorReason()).toList();
    }

    public boolean error() {
        return errorReason != null;
    }

    BidRow withError(String reason) {
        return new BidRow(rowNo, hospCode, insCodeRaw, insCode, ingredient, spec, form, bidGroup, exitPrevent,
                candCodes, company, reason);
    }
}
