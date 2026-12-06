package kr.medicode.stdcode;

/** 표준코드 CSV 한 줄(머리글 다음 줄부터 lineNo = 2). 원본 줄은 고치지 않고 raw_line 으로 저장한다. */
public record StdCsvLine(long lineNo, String text) {
}
