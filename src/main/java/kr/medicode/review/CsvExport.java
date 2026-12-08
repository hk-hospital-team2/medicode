package kr.medicode.review;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import jakarta.servlet.http.HttpServletResponse;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

/**
 * CSV 내보내기 공통(MDC-023). 김형준 버전 ExportController 방식을 따른다.
 * <ul>
 *   <li>UTF-8 + BOM: 엑셀에서 열어도 한글이 깨지지 않는다</li>
 *   <li>코드 열은 ="012345678" 로 써서 엑셀이 숫자로 바꿔 앞자리 0을 지우지 않게 한다(MDC-029)</li>
 *   <li>글자 열이 = + - @ 로 시작하면 앞에 ' 를 붙여 수식으로 실행되지 않게 한다</li>
 * </ul>
 */
final class CsvExport {

    private CsvExport() {
    }

    static CSVPrinter open(HttpServletResponse res, String name) throws IOException {
        String file = URLEncoder.encode("MediCode_" + name + "_" + LocalDate.now() + ".csv", StandardCharsets.UTF_8)
                .replace("+", "%20");
        res.setContentType("text/csv; charset=UTF-8");
        res.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + file);
        Writer w = new OutputStreamWriter(res.getOutputStream(), StandardCharsets.UTF_8);
        w.write('﻿');
        return new CSVPrinter(w, CSVFormat.DEFAULT);
    }

    /** 코드 값: 엑셀에서 글자로 남도록 ="값" */
    static String code(String code) {
        return code == null || code.isEmpty() ? "" : "=\"" + code.replace("\"", "") + "\"";
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 시각 값: 엑셀이 바로 읽는 2026-12-07 15:06:42 모양(가운데 T 없이) */
    static String time(LocalDateTime t) {
        return t == null ? "" : t.format(TIME);
    }

    /** 글자 값: 수식처럼 시작하면 ' 를 붙인다 */
    static String text(Object v) {
        if (v == null) {
            return "";
        }
        String s = v.toString();
        return !s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0 ? "'" + s : s;
    }
}
