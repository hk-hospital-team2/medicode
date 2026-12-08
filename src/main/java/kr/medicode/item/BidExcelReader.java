package kr.medicode.item;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

/**
 * 일산병원 「의약품 입찰품목 내역서」(xlsx) 읽기(MDC-006).
 * <ul>
 *   <li>첫 시트만 읽는다(퇴장방지 파일의 두 번째 시트는 지난해 목록이라 읽지 않는다).</li>
 *   <li>머리글 줄은 위 15줄 안에서 '약품코드'와 '표준코드'가 함께 있는 줄이다. 열은 이름으로 찾는다
 *       (수시형 중 '그룹' 열이 없어 한 칸씩 밀린 파일이 있다).</li>
 *   <li>정기형(입찰그룹명·성분명·제품코드1~5)과 수시형(약품명·제약회사)을 머리글로 가린다.</li>
 *   <li>셀은 모두 문자열로 받는다. 숫자로 저장된 코드는 소수점 없이 바꾸고, 8자리 보험코드는 앞에 0을 붙인다(MDC-029).</li>
 *   <li>원내코드와 품목명이 모두 빈 줄(그룹 요약·합계·빈 줄)은 품목이 아니라 건너뛴다.</li>
 * </ul>
 * '표준코드' 열이 9자리 숫자가 아닌 것('없음' 등)은 오류 행이 아니다. 보험코드만 비워 두고 점검(CHK-001)이 찾는다.
 */
public final class BidExcelReader {

    public static final String REGULAR = "REGULAR";
    public static final String ADHOC = "ADHOC";

    static final String HOSP = "약품코드", INS = "표준코드";
    private static final int HEADER_SEARCH_ROWS = 15;

    private BidExcelReader() {
    }

    public static BidSheet read(InputStream in) {
        try (Workbook wb = WorkbookFactory.create(in)) {
            return read(wb.getSheetAt(0));
        } catch (IOException | RuntimeException e) {
            if (e instanceof BidException be) {
                throw be;
            }
            throw new BidException(org.springframework.http.HttpStatus.BAD_REQUEST,
                    "엑셀 파일(xlsx)로 읽을 수 없습니다. 병원 게시판에서 받은 파일을 그대로 올려 주세요.");
        }
    }

    static BidSheet read(Sheet sheet) {
        int headerIdx = -1;
        Map<String, Integer> col = new HashMap<>();
        for (int i = 0; i <= Math.min(sheet.getLastRowNum(), HEADER_SEARCH_ROWS - 1); i++) {
            Map<String, Integer> names = headerNames(sheet.getRow(i));
            if (names.containsKey(HOSP) && names.containsKey(INS)) {
                headerIdx = i;
                col = names;
                break;
            }
        }
        if (headerIdx < 0) {
            return new BidSheet(null, 0, List.of(), List.of(
                    "위 " + HEADER_SEARCH_ROWS + "줄 안에 '약품코드'와 '표준코드' 열 이름이 있는 줄이 없습니다. 입찰품목 내역서가 맞는지 확인하세요."));
        }
        String form = col.containsKey("성분명") && col.containsKey("입찰그룹명") ? REGULAR
                : col.containsKey("약품명") && col.containsKey("제약회사") ? ADHOC : null;
        if (form == null) {
            return new BidSheet(null, headerIdx + 1, List.of(), List.of(
                    "정기형(입찰그룹명·성분명) 또는 수시형(약품명·제약회사) 양식이 아닙니다. 열 이름을 확인하세요."));
        }
        List<String> required = form.equals(REGULAR) ? List.of(HOSP, INS, "성분명", "규격") : List.of(HOSP, INS, "약품명");
        List<String> problems = new ArrayList<>();
        for (String r : required) {
            if (!col.containsKey(r)) {
                problems.add("필수 열 '" + r + "'이(가) 없습니다.");
            }
        }
        if (!problems.isEmpty()) {
            return new BidSheet(form, headerIdx + 1, List.of(), problems);
        }

        List<BidRow> rows = new ArrayList<>();
        Map<String, Integer> firstRowOf = new LinkedHashMap<>();
        for (int i = headerIdx + 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            if (row == null) {
                continue;
            }
            BidRow r = form.equals(REGULAR) ? regular(row, col) : adhoc(row, col);
            if (r == null) {
                continue;   // 품목이 아닌 줄
            }
            String reason = check(r);
            if (reason == null) {
                Integer first = firstRowOf.putIfAbsent(r.hospCode(), r.rowNo());
                if (first != null) {
                    reason = "같은 파일 " + first + "행과 원내코드가 같습니다.";
                }
            }
            rows.add(reason == null ? r : fit(r).withError(reason));
        }
        if (rows.stream().noneMatch(r -> !r.error())) {
            problems.add("읽을 품목 행이 없습니다. 머리글은 " + (headerIdx + 1) + "행에서 찾았습니다.");
            problems.addAll(BidRow.firstErrors(rows));
        }
        return new BidSheet(form, headerIdx + 1, rows, problems);
    }

    private static BidRow regular(Row row, Map<String, Integer> col) {
        String hosp = text(row, col.get(HOSP));
        String ingredient = text(row, col.get("성분명"));
        if (hosp == null && ingredient == null) {
            return null;
        }
        String raw = text(row, col.get(INS));
        String ins = insCode(raw);
        StringJoiner cand = new StringJoiner(",");
        String company = null;
        for (int k = 1; k <= 5; k++) {
            String c = insCode(text(row, col.get("제품코드" + k)));
            if (c != null) {
                cand.add(c);
                if (k == 1 && c.equals(ins)) {      // 팀 대조 규칙(I-19): 후보 1번이 이 코드일 때만 그 회사로 비교
                    company = text(row, col.get("입찰선정회사1"));
                }
            }
        }
        String exit = text(row, col.get("퇴장방지"));
        return new BidRow(row.getRowNum() + 1, hosp, raw, ins, ingredient, text(row, col.get("규격")),
                text(row, col.get("제형분류")), text(row, col.get("입찰그룹명")),
                exit != null && (exit.equalsIgnoreCase("O") || exit.equals("○")),
                cand.length() == 0 ? null : cand.toString(), company, null);
    }

    private static BidRow adhoc(Row row, Map<String, Integer> col) {
        String hosp = text(row, col.get(HOSP));
        String name = text(row, col.get("약품명"));
        if (hosp == null && name == null) {
            return null;
        }
        String raw = text(row, col.get(INS));
        String amount = text(row, col.get("함량"));
        String unit = text(row, col.get("단위"));
        String spec = amount == null ? unit : unit == null ? amount : amount + " " + unit;
        return new BidRow(row.getRowNum() + 1, hosp, raw, insCode(raw), name, spec, null, text(row, col.get("구분")),
                false, null, text(row, col.get("제약회사")), null);
    }

    /** 오류 원인. 없으면 null. */
    static String check(BidRow r) {
        if (r.hospCode() == null) {
            return "원내코드(약품코드)가 비어 있습니다.";
        }
        if (r.hospCode().length() > 12) {
            return "원내코드가 12자를 넘습니다.";
        }
        if (tooLong(r.ingredient(), 300) || tooLong(r.spec(), 200) || tooLong(r.form(), 50)
                || tooLong(r.bidGroup(), 100) || tooLong(r.insCodeRaw(), 20) || tooLong(r.company(), 100)) {
            return "값이 너무 깁니다(성분명 300·규격 200·제형 50·입찰그룹 100·표준코드 20·업체명 100자까지).";
        }
        return null;
    }

    /** 오류 행도 원인을 보여 주려고 저장하므로 열 크기에 맞춰 자른다. */
    static BidRow fit(BidRow r) {
        return new BidRow(r.rowNo(), cut(r.hospCode(), 12), cut(r.insCodeRaw(), 20), r.insCode(), cut(r.ingredient(), 300),
                cut(r.spec(), 200), cut(r.form(), 50), cut(r.bidGroup(), 100), r.exitPrevent(), cut(r.candCodes(), 100),
                cut(r.company(), 100), null);
    }

    /** 9자리 숫자면 그대로, 8자리 숫자면 앞에 0, 그 밖('없음', 'A03900711' 등)은 null. */
    public static String insCode(String raw) {
        if (raw == null) {
            return null;
        }
        String v = raw.strip();
        if (v.length() == 8 && v.chars().allMatch(c -> c >= '0' && c <= '9')) {
            return "0" + v;
        }
        return v.length() == 9 && v.chars().allMatch(c -> c >= '0' && c <= '9') ? v : null;
    }

    private static Map<String, Integer> headerNames(Row row) {
        Map<String, Integer> names = new HashMap<>();
        if (row == null) {
            return names;
        }
        for (Cell c : row) {
            String v = text(c);
            if (v != null) {
                names.putIfAbsent(v.replaceAll("\\s+", ""), c.getColumnIndex());
            }
        }
        return names;
    }

    private static String text(Row row, Integer idx) {
        return idx == null ? null : text(row.getCell(idx));
    }

    /** 셀을 문자열로. 숫자는 지수·소수점 없이(653102471.0 → "653102471"). 비었으면 null. */
    public static String text(Cell c) {
        if (c == null) {
            return null;
        }
        CellType t = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        String v = switch (t) {
            case STRING -> c.getStringCellValue();
            case NUMERIC -> BigDecimal.valueOf(c.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case BOOLEAN -> String.valueOf(c.getBooleanCellValue());
            default -> null;
        };
        if (v == null) {
            return null;
        }
        v = v.strip();
        return v.isEmpty() ? null : v;
    }

    private static boolean tooLong(String v, int max) {
        return v != null && v.length() > max;
    }

    private static String cut(String v, int max) {
        return v == null || v.length() <= max ? v : v.substring(0, max);
    }
}
