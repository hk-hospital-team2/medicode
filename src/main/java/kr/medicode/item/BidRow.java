package kr.medicode.item;

/**
 * 입찰품목 내역서 한 행(bid_item). 엑셀 행 번호를 함께 둔다.
 * insCodeRaw 는 '표준코드' 열 원본 값, insCode 는 9자리로 맞춘 보험코드(8자리면 앞에 0, 아니면 null).
 * errorReason 이 있으면 오류 행이라 병합하지 않는다.
 */
public record BidRow(int rowNo, String hospCode, String insCodeRaw, String insCode, String ingredient, String spec,
                     String form, String bidGroup, boolean exitPrevent, String candCodes, String errorReason) {

    public boolean error() {
        return errorReason != null;
    }

    BidRow withError(String reason) {
        return new BidRow(rowNo, hospCode, insCodeRaw, insCode, ingredient, spec, form, bidGroup, exitPrevent,
                candCodes, reason);
    }
}
