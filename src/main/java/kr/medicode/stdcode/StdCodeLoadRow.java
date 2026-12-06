package kr.medicode.stdcode;

import java.time.LocalDate;

/** std_code 에 넣을 한 행. 코드는 모두 문자열(앞자리 0 보존, MDC-029). std9·rep9 는 DB가 계산한다. */
public record StdCodeLoadRow(long versionId, String stdCode, String repCode, String productCode, String itemSeq,
                             String productName, String company, String companyNorm, String spec,
                             String specialClass, LocalDate cancelDate, LocalDate transferEndDate, String rawLine) {
}
