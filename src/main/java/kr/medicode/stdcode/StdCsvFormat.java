package kr.medicode.stdcode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

/**
 * 심평원 의약품 표준코드 CSV 형식(MDC-003). cp949, 머리글 1줄 + 22열.
 * 코드 값 뒤에 공백이 붙어 있어 모두 앞뒤 공백을 지운다. 한 줄에 한 행이다(값 안에 줄바꿈 없음).
 */
public final class StdCsvFormat {

    /** 2024-10-14 이후 판의 머리글. 순서까지 맞아야 적재한다(예전 판의 다른 이름은 OLD_NAMES). */
    public static final List<String> HEADER = List.of(
            "한글상품명", "업체명", "약품규격", "제품총수량", "제형구분", "포장형태", "품목기준코드", "품목허가일자",
            "전문일반구분", "대표코드", "표준코드", "제품코드(개정후)", "일반명코드(성분명코드)", "비고", "취소일자",
            "양도양수적용(공고)일자", "양도양수종료일자", "일련번호생략여부", "일련번호생략사유", "국제표준코드(ATC코드)",
            "특수관리약품구분", "의약품판독장비구분");

    /**
     * 예전 판의 열 이름(2023-10-30판). 9번째 '전문_일반', 20번째 'ATC코드'만 다르고 순서·개수는 같다.
     * 두 열 모두 적재에 쓰지 않는 열이라 옛 이름도 받는다.
     */
    static final java.util.Map<Integer, String> OLD_NAMES = java.util.Map.of(8, "전문_일반", 19, "ATC코드");

    static final int PRODUCT_NAME = 0, COMPANY = 1, SPEC = 2, ITEM_SEQ = 6, REP_CODE = 9, STD_CODE = 10,
            PRODUCT_CODE = 11, CANCEL_DATE = 14, TRANSFER_END_DATE = 16, SPECIAL_CLASS = 20;

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT;
    private static final LocalDate NO_END = LocalDate.of(9999, 12, 31);

    private StdCsvFormat() {
    }

    /**
     * 적재 전에 표준코드 열을 훑는다(MDC-003 ②). 13자리 표준코드 가운데 절반 넘게 뒤 7자리가 0이면(예: 8806420000000)
     * 엑셀에서 열었다 저장해 코드가 숫자로 바뀐(앞 6자리만 남은) 파일로 보고 문제를 돌려준다. 비어 있으면 맞는 것.
     * 실제 원본(2025-10-31·2026-08-31판)에는 이런 코드가 한 행도 없다.
     * 적재(StdCsvLineReader·toRow)처럼 한 줄씩 나눠, 따옴표가 깨진 줄 하나 때문에 전체가 멈추지 않게 그 줄만 건너뛴다.
     */
    public static List<String> checkCodes(Reader in) throws IOException {
        long codes = 0;
        long zeroTail = 0;
        String example = null;
        BufferedReader r = new BufferedReader(in);
        r.readLine();   // 머리글
        for (String line = r.readLine(); line != null; line = r.readLine()) {
            List<String> f;
            try {
                f = split(line);
            } catch (IOException | RuntimeException e) {
                continue;
            }
            if (f.size() != HEADER.size()) {
                continue;
            }
            String code = f.get(STD_CODE).strip();
            if (isDigits(code, 13)) {
                codes++;
                if (code.endsWith("0000000")) {
                    zeroTail++;
                    example = example == null ? code : example;
                }
            }
        }
        if (codes > 0 && zeroTail * 2 > codes) {
            return List.of(String.format("표준코드 %,d개 중 %,d개(%.1f%%)가 뒤 7자리가 0입니다(예: %s). 엑셀에서 열었다 저장하면 13자리 코드가 "
                    + "숫자로 바뀌어 이렇게 됩니다. 공공데이터포털에서 받은 원본 CSV를 그대로 올려 주세요.",
                    codes, zeroTail, zeroTail * 100.0 / codes, example));
        }
        return List.of();
    }

    /** 머리글이 기존 형식과 다르면 무엇이 다른지 돌려준다. 비어 있으면 맞는 것. */
    public static List<String> checkHeader(String headerLine) {
        List<String> problems = new ArrayList<>();
        if (headerLine == null) {
            problems.add("파일이 비어 있습니다.");
            return problems;
        }
        List<String> actual;
        try {
            actual = split(headerLine.startsWith("﻿") ? headerLine.substring(1) : headerLine)
                    .stream().map(String::strip).toList();
        } catch (IOException e) {
            problems.add("머리글을 CSV로 읽을 수 없습니다.");
            return problems;
        }
        if (actual.size() != HEADER.size()) {
            problems.add("열 개수가 " + actual.size() + "개입니다(기존 형식 " + HEADER.size() + "개).");
        }
        for (int i = 0; i < Math.min(actual.size(), HEADER.size()); i++) {
            if (!HEADER.get(i).equals(actual.get(i)) && !OLD_NAMES.getOrDefault(i, "").equals(actual.get(i))) {
                problems.add((i + 1) + "번째 열이 '" + actual.get(i) + "'입니다(기존 형식 '" + HEADER.get(i) + "').");
            }
        }
        if (problems.size() > 5) {
            int more = problems.size() - 5;
            problems = new ArrayList<>(problems.subList(0, 5));
            problems.add("그 밖에 " + more + "건 더 다릅니다. 글자 형식(cp949)이 맞는지도 확인하세요.");
        }
        return problems;
    }

    /** 한 줄을 적재할 행으로 바꾼다. 표준코드가 13자리 숫자가 아니거나 값이 열 크기를 넘으면 null(건너뜀). */
    public static StdCodeLoadRow toRow(long versionId, StdCsvLine line) {
        List<String> f;
        try {
            f = split(line.text());
        } catch (IOException | RuntimeException e) {
            return null;
        }
        if (f.size() != HEADER.size()) {
            return null;
        }
        String stdCode = f.get(STD_CODE).strip();
        if (!isDigits(stdCode, 13)) {
            return null;
        }
        String repCode = f.get(REP_CODE).strip();
        String productName = htmlText(f.get(PRODUCT_NAME));
        String company = blankToNull(f.get(COMPANY));
        String spec = blankToNull(f.get(SPEC));
        String itemSeq = blankToNull(f.get(ITEM_SEQ));
        String special = blankToNull(f.get(SPECIAL_CLASS));
        if (productName.isEmpty() || tooLong(productName, 300) || tooLong(company, 100) || tooLong(spec, 200)
                || tooLong(itemSeq, 9) || tooLong(special, 20)) {
            return null;
        }
        LocalDate cancel;
        LocalDate transferEnd;
        try {
            cancel = date(f.get(CANCEL_DATE));
            transferEnd = date(f.get(TRANSFER_END_DATE));
        } catch (DateTimeParseException e) {
            return null;
        }
        if (NO_END.equals(transferEnd)) {
            transferEnd = null;   // 9999-12-31 은 끝 없음
        }
        return new StdCodeLoadRow(versionId, stdCode, isDigits(repCode, 13) ? repCode : null,
                productCode(f.get(PRODUCT_CODE)), itemSeq, productName, company, CompanyNames.normalize(company), spec,
                special, cancel, transferEnd, line.text());
    }

    /**
     * 심평원 원본 제품명에 글자로 섞인 HTML 문자(2026-08-31판 기준 &amp;nbsp; 1,296행, &amp;gt; 22행)를 실제 글자로 바꾼다.
     * 원본 줄(raw_line)은 그대로 두고, 겹친 공백은 하나로 줄인다.
     */
    static String htmlText(String raw) {
        if (raw == null) {
            return "";
        }
        String v = raw;
        if (v.indexOf('&') >= 0) {
            v = v.replace("&nbsp;", " ").replace("&gt;", ">").replace("&lt;", "<").replace("&quot;", "\"")
                    .replace("&#39;", "'").replace("&amp;", "&");
        }
        return v.replaceAll("\\s{2,}", " ").strip();
    }

    /** 제품코드(보험코드) 9자리. 8자리면 앞에 0을 붙인다. 비었거나 숫자가 아니면 null. */
    static String productCode(String raw) {
        String v = raw == null ? "" : raw.strip();
        if (isDigits(v, 8)) {
            return "0" + v;
        }
        return isDigits(v, 9) ? v : null;
    }

    /**
     * yyyy-MM-dd 또는 yyyyMMdd(일부 행). 비어 있으면 null.
     * 원본에 없는 날짜(2026-08-31판의 양도양수종료일자 "20111131" 5행)는 그 달 마지막 날로 맞춘다. 원본 값은 raw_line 에 남는다.
     */
    static LocalDate date(String raw) {
        String v = raw == null ? "" : raw.strip();
        if (v.isEmpty()) {
            return null;
        }
        String d = v.length() == 8 ? v.substring(0, 4) + "-" + v.substring(4, 6) + "-" + v.substring(6) : v;
        if (!d.matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new DateTimeParseException("날짜 형식 아님", v, 0);
        }
        YearMonth month;
        try {
            month = YearMonth.of(Integer.parseInt(d.substring(0, 4)), Integer.parseInt(d.substring(5, 7)));
        } catch (DateTimeException e) {
            throw new DateTimeParseException("없는 달", v, 0);
        }
        int day = Integer.parseInt(d.substring(8));
        if (day < 1 || day > 31) {
            throw new DateTimeParseException("없는 날", v, 0);
        }
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }

    private static List<String> split(String line) throws IOException {
        try (CSVParser p = CSVParser.parse(new StringReader(line), FORMAT)) {
            List<CSVRecord> records = p.getRecords();
            if (records.size() != 1) {
                return List.of();
            }
            return records.get(0).toList();
        }
    }

    private static boolean isDigits(String v, int len) {
        return v.length() == len && v.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    private static String blankToNull(String v) {
        if (v == null) {
            return null;
        }
        String s = v.strip();
        return s.isEmpty() ? null : s;
    }

    private static boolean tooLong(String v, int max) {
        return v != null && v.length() > max;
    }
}
