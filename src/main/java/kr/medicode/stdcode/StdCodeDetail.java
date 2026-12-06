package kr.medicode.stdcode;

import java.time.LocalDate;

/** 선택한 표준코드 행의 심평원 정보(검색 화면 오른쪽 상세, MDC-005 ②). */
public record StdCodeDetail(long stdId, long versionId, LocalDate baseDate, String stdCode, String repCode,
                            String std9, String productCode, String itemSeq, String productName, String company, String spec,
                            String specialClass, LocalDate cancelDate, LocalDate transferEndDate) {
}
