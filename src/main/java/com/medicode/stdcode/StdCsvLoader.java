package com.medicode.stdcode;

import com.medicode.common.BusinessException;
import com.medicode.common.Texts;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 심평원 약가마스터 의약품표준코드 CSV(cp949, 22개 열)를 읽어 std_code에 나눠 저장한다.
 * 제품코드가 8자리면 앞에 0을 붙여 9자리로 맞춘다.
 */
@Component
public class StdCsvLoader {

    public static final Charset CP949 = Charset.forName("MS949");
    private static final int BATCH = 5000;
    private static final String INSERT = "INSERT IGNORE INTO std_code (version_id, std_code, std9, std8, rep_code, rep9, product_code, item_code, "
        + "product_name, company, spec, form_type, pack_type, rx_type, ingredient_code, cancel_date, transfer_start, transfer_end, "
        + "atc_code, special_mgmt) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";

    private final JdbcTemplate jdbc;

    public StdCsvLoader(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 적재 결과: 파일 행 수 = 저장 + 건너뜀(표준코드 형식 오류) + 중복(같은 표준코드가 두 번). */
    public record Stats(int read, int inserted, int skipped, int duplicated) {
    }

    public Stats load(InputStream in, long versionId) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, CP949), 1 << 16);
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).setIgnoreSurroundingSpaces(true).get();
        try (CSVParser parser = CSVParser.parse(reader, format)) {
            Columns col = Columns.of(parser.getHeaderNames());
            List<Object[]> batch = new ArrayList<>(BATCH);
            int read = 0, skipped = 0, total = 0;
            for (CSVRecord r : parser) {
                read++;
                String std = Texts.clean(col.get(r, col.std));
                if (std.length() < 12) {
                    skipped++;
                    continue;
                }
                String product = Texts.clean(col.get(r, col.product)).replaceAll("\\D", "");
                if (product.length() == 8) {
                    product = "0" + product;
                }
                if (product.length() != 9) {
                    product = null;
                }
                batch.add(new Object[] {
                    versionId, Texts.cut(std, 13), std.substring(3, 12), std.substring(3, 11),
                    Texts.cut(Texts.clean(col.get(r, col.rep)), 13), rep9(Texts.clean(col.get(r, col.rep))), product,
                    Texts.cut(Texts.clean(col.get(r, col.item)), 20),
                    Texts.cut(Texts.clean(col.get(r, col.name)), 500), Texts.cut(Texts.clean(col.get(r, col.company)), 200),
                    Texts.cut(Texts.clean(col.get(r, col.spec)), 500), Texts.cut(Texts.clean(col.get(r, col.form)), 60),
                    Texts.cut(Texts.clean(col.get(r, col.pack)), 60), Texts.cut(Texts.clean(col.get(r, col.rx)), 30),
                    Texts.cut(Texts.clean(col.get(r, col.ingredient)), 30), date(col.get(r, col.cancel)),
                    date(col.get(r, col.tstart)), date(col.get(r, col.tend)),
                    Texts.cut(Texts.clean(col.get(r, col.atc)), 30), Texts.cut(Texts.clean(col.get(r, col.special)), 60)
                });
                if (batch.size() >= BATCH) {
                    total += flush(batch);
                }
            }
            total += flush(batch);
            return new Stats(read, total, skipped, read - skipped - total);
        }
    }

    private int flush(List<Object[]> batch) {
        if (batch.isEmpty()) {
            return 0;
        }
        int n = 0;
        for (int c : jdbc.batchUpdate(INSERT, batch)) {
            n += c > 0 ? c : (c == java.sql.Statement.SUCCESS_NO_INFO ? 1 : 0);   // INSERT IGNORE로 걸러진 중복은 0
        }
        batch.clear();
        return n;
    }

    private static String rep9(String rep) {
        return rep.length() >= 12 ? rep.substring(3, 12) : null;
    }

    private static String date(String s) {
        String v = Texts.clean(s);
        return v.isEmpty() ? null : Texts.cut(v, 10);
    }

    /** 헤더 이름으로 열 위치를 찾는다. 판마다 열 이름이 조금씩 달라 앞부분·포함 여부로 찾는다. */
    static final class Columns {
        int name = -1, company = -1, spec = -1, form = -1, pack = -1, item = -1, rx = -1, rep = -1, std = -1, product = -1,
            ingredient = -1, cancel = -1, tstart = -1, tend = -1, atc = -1, special = -1;

        static Columns of(List<String> headers) {
            Columns c = new Columns();
            Map<String, Integer> idx = new HashMap<>();
            for (int i = 0; i < headers.size(); i++) {
                idx.put(Texts.key(headers.get(i)), i);
            }
            for (Map.Entry<String, Integer> e : idx.entrySet()) {
                String h = e.getKey();
                int i = e.getValue();
                if (h.startsWith("한글상품명")) c.name = i;
                else if (h.equals("업체명")) c.company = i;
                else if (h.equals("약품규격")) c.spec = i;
                else if (h.equals("제형구분")) c.form = i;
                else if (h.equals("포장형태")) c.pack = i;
                else if (h.equals("품목기준코드")) c.item = i;
                else if (h.equals("전문일반구분")) c.rx = i;
                else if (h.equals("대표코드")) c.rep = i;
                else if (h.equals("표준코드")) c.std = i;
                else if (h.startsWith("제품코드")) c.product = i;
                else if (h.startsWith("일반명코드")) c.ingredient = i;
                else if (h.equals("취소일자")) c.cancel = i;
                else if (h.contains("양도양수") && h.contains("종료")) c.tend = i;
                else if (h.contains("양도양수")) c.tstart = i;
                else if (h.contains("ATC")) c.atc = i;
                else if (h.startsWith("특수관리")) c.special = i;
            }
            if (headers.size() != 22 || c.std < 0 || c.product < 0 || c.item < 0 || c.name < 0 || c.company < 0
                || c.cancel < 0 || c.tend < 0 || c.rep < 0) {
                throw new BusinessException("심평원 표준코드 파일의 열 구성이 다릅니다 (열 " + headers.size()
                    + "개). 약가마스터 의약품표준코드 CSV(22개 열)인지 확인하세요.");
            }
            return c;
        }

        String get(CSVRecord r, int i) {
            return i < 0 || i >= r.size() ? "" : r.get(i);
        }
    }
}
