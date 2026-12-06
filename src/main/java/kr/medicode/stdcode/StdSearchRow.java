package kr.medicode.stdcode;

import java.time.LocalDate;

/** 표준코드 검색 목록 한 줄(MDC-005). 코드는 모두 문자열(앞자리 0 보존, MDC-029). */
public record StdSearchRow(long stdId, String stdCode, String productCode, String productName, String company,
                           String spec, LocalDate cancelDate, LocalDate transferEndDate) {

    /** 허가 취소 또는 양도양수로 사용이 끝난 코드면 목록에 표시한다. */
    public boolean ended() {
        return cancelDate != null || transferEndDate != null;
    }
}
