package kr.medicode.item;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.http.HttpStatus;

/**
 * 병원 약 목록 CSV 를 입찰 내역서와 같은 {@link BidSheet} 로 읽는다. 엑셀 읽기({@link BidExcelReader})와 같은 모양을 내므로
 * 저장·병합·연결·점검은 그대로 쓴다. 양식은 수시형(ADHOC)으로 본다.
 * <p>머리글(첫 줄) 열: 원내코드(필수), 보험코드, 성분명, 규격, 제형, 업체명, 입찰그룹, 퇴장방지(Y/N, 빈칸은 N).
 * 열 순서는 상관없고 모르는 열은 무시한다. 코드는 모두 문자열로 읽어 앞자리 0을 지킨다.
 * 글자 코드는 UTF-8(BOM 허용)을 먼저 보고 깨지면 cp949 로 읽는다.
 * 행 번호는 파일의 줄 번호(머리글이 1)이고, 값 안에 줄바꿈이 있으면 그 행이 시작한 줄이다.
 */
public final class BidCsvReader {

    static final String HOSP = "원내코드";
    private static final Charset CP949 = Charset.forName("MS949");

    private BidCsvReader() {
    }

    public static BidSheet read(InputStream in) {
        String text;
        try {
            text = decode(in.readAllBytes());
        } catch (IOException e) {
            throw new BidException(HttpStatus.BAD_REQUEST, "CSV 파일을 읽을 수 없습니다.");
        }
        List<String> problems = new ArrayList<>();
        List<BidRow> rows = new ArrayList<>();
        try (CSVParser parser = CSVFormat.DEFAULT.builder().setIgnoreEmptyLines(true).get().parse(new StringReader(text))) {
            Map<String, Integer> col = null;
            Map<String, Integer> firstRowOf = new LinkedHashMap<>();
            for (CSVRecord rec : parser) {
                if (col == null) {
                    col = header(rec);
                    if (!col.containsKey(HOSP)) {
                        problems.add("머리글에 '" + HOSP + "' 열이 없습니다. 첫 줄에 열 이름을 정확히 적어 주세요"
                                + "(원내코드, 보험코드, 성분명, 규격, 제형, 업체명, 입찰그룹, 퇴장방지).");
                        return new BidSheet("ADHOC", 1, rows, problems);
                    }
                    continue;
                }
                int newlines = 0;
                for (String v : rec) {
                    newlines += (int) v.chars().filter(c -> c == '\n').count();
                }
                int rowNo = (int) parser.getCurrentLineNumber() - newlines;
                rows.add(row(rec, col, rowNo, firstRowOf));
            }
        } catch (IOException | RuntimeException e) {
            throw new BidException(HttpStatus.BAD_REQUEST, "CSV 파일 형식이 올바르지 않습니다: " + e.getMessage());
        }
        if (rows.stream().noneMatch(r -> !r.error())) {
            problems.add(rows.isEmpty() && text.isBlank() ? "빈 파일입니다. 머리글과 품목 행이 있어야 합니다."
                    : "읽을 품목 행이 없습니다.");
            problems.addAll(BidRow.firstErrors(rows));
        }
        return new BidSheet("ADHOC", 1, rows, problems);
    }

    private static BidRow row(CSVRecord rec, Map<String, Integer> col, int rowNo, Map<String, Integer> firstRowOf) {
        String hosp = value(rec, col, HOSP);
        String raw = value(rec, col, "보험코드");
        String exit = value(rec, col, "퇴장방지");
        BidRow r = new BidRow(rowNo, hosp, raw, BidExcelReader.insCode(raw), value(rec, col, "성분명"), value(rec, col, "규격"),
                value(rec, col, "제형"), value(rec, col, "입찰그룹"), "Y".equalsIgnoreCase(exit), null,
                value(rec, col, "업체명"), null);
        String reason = BidExcelReader.check(r);
        if (reason == null && exit != null && !"Y".equalsIgnoreCase(exit) && !"N".equalsIgnoreCase(exit)) {
            reason = "퇴장방지는 Y 또는 N 이어야 합니다(받은 값: " + (exit.length() > 10 ? exit.substring(0, 10) : exit) + ").";
        }
        if (reason == null) {
            Integer first = firstRowOf.putIfAbsent(hosp, rowNo);
            if (first != null) {
                reason = "같은 파일 " + first + "행과 원내코드가 같습니다.";
            }
        }
        return reason == null ? r : BidExcelReader.fit(r).withError(reason);
    }

    private static Map<String, Integer> header(CSVRecord rec) {
        Map<String, Integer> col = new LinkedHashMap<>();
        for (int i = 0; i < rec.size(); i++) {
            col.putIfAbsent(rec.get(i).strip(), i);
        }
        return col;
    }

    private static String value(CSVRecord rec, Map<String, Integer> col, String name) {
        Integer i = col.get(name);
        if (i == null || i >= rec.size()) {
            return null;
        }
        String v = rec.get(i).strip();
        return v.isEmpty() ? null : v;
    }

    /** UTF-8(BOM 허용)로 엄격하게 풀어 보고, 안 되면 cp949. */
    private static String decode(byte[] bytes) {
        try {
            String s = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            return s.startsWith("﻿") ? s.substring(1) : s;
        } catch (CharacterCodingException e) {
            return new String(bytes, CP949);
        }
    }
}
