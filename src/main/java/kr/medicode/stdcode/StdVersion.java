package kr.medicode.stdcode;

import java.time.LocalDate;

/** 현재 표준코드 판. 검색 결과에 기준일을 함께 보여 준다(MDC-029). */
public record StdVersion(long versionId, LocalDate baseDate, int rowCount) {
}
