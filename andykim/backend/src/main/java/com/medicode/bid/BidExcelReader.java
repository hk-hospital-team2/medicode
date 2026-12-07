package com.medicode.bid;

import com.medicode.bid.BidModels.BidRow;
import com.medicode.common.BusinessException;
import com.medicode.common.Texts;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

/**
 * 일산병원 입찰품목 내역서(xlsx)를 읽는다. 두 양식을 구분한다.
 * <ul>
 *   <li>정기형: 성분명·규격·입찰그룹명·퇴장방지·입찰선정회사/제품코드1~5 (그룹별 투찰가)</li>
 *   <li>수시형: 약품명·제품명(한글)·제약회사·함량·단위 (입찰 후보 칸 없음)</li>
 * </ul>
 * "약품코드"와 "표준코드" 열이 있는 시트만 읽고, 소계·총합계 행은 건너뛴다.
 */
@Component
public class BidExcelReader {

    public static class Result {
        public String formType;
        public List<BidRow> rows = new ArrayList<>();
        public List<String> errors = new ArrayList<>();
    }

    private final DataFormatter fmt = new DataFormatter();

    public Result read(InputStream in) throws IOException {
        try (Workbook wb = WorkbookFactory.create(in)) {
            for (Sheet sheet : wb) {
                int headerRow = findHeader(sheet);
                if (headerRow < 0) {
                    continue;
                }
                return readSheet(sheet, headerRow);
            }
        }
        throw new BusinessException("\"약품코드\"·\"표준코드\" 열이 있는 시트를 찾지 못했습니다. 일산병원 입찰품목 내역서인지 확인하세요.");
    }

    private int findHeader(Sheet sheet) {
        int last = Math.min(sheet.getLastRowNum(), 20);
        for (int i = 0; i <= last; i++) {
            Row r = sheet.getRow(i);
            if (r == null) {
                continue;
            }
            boolean code = false, std = false;
            for (Cell c : r) {
                String h = Texts.key(text(c));
                if (h.equals("약품코드")) code = true;
                if (h.equals("표준코드")) std = true;
            }
            if (code && std) {
                return i;
            }
        }
        return -1;
    }

    private Result readSheet(Sheet sheet, int headerRow) {
        Map<String, Integer> col = new HashMap<>();
        for (Cell c : sheet.getRow(headerRow)) {
            String h = Texts.key(text(c));
            if (!h.isEmpty()) {
                col.putIfAbsent(h, c.getColumnIndex());
                int p = h.indexOf('(');
                if (p > 0) {
                    col.putIfAbsent(h.substring(0, p), c.getColumnIndex());
                }
            }
        }
        Result res = new Result();
        boolean regular = col.containsKey("성분명") && col.containsKey("제품코드1");
        res.formType = regular ? "정기형" : "수시형";
        if (!col.containsKey("약품코드") || !col.containsKey("표준코드")) {
            throw new BusinessException("필수 열(약품코드·표준코드)이 없습니다.");
        }
        int rowNo = 0;
        for (int i = headerRow + 1; i <= sheet.getLastRowNum(); i++) {
            Row r = sheet.getRow(i);
            if (r == null) {
                continue;
            }
            String code = Texts.clean(get(r, col, "약품코드"));
            if (code.isEmpty() || !code.matches("[A-Za-z0-9][A-Za-z0-9_\\-\\.]*")) {
                continue;
            }
            BidRow b = new BidRow();
            b.rowNo = ++rowNo;
            b.hospCode = Texts.cut(code, 40);
            b.stdCol = Texts.cut(Texts.clean(get(r, col, "표준코드")), 40);
            if (b.stdCol.isEmpty()) {
                res.errors.add((i + 1) + "행 " + code + ": 표준코드 열이 비어 있음");
            }
            if (regular) {
                b.ingredient = Texts.cut(Texts.clean(get(r, col, "성분명")), 500);
                b.spec = Texts.cut(Texts.clean(get(r, col, "규격")), 200);
                b.groupName = Texts.clean(get(r, col, "입찰그룹명"));
                b.toejang = Texts.clean(get(r, col, "퇴장방지"));
                b.formClass = Texts.clean(get(r, col, "제형분류"));
                b.efficacy = Texts.cut(Texts.clean(get(r, col, "효능분류")), 120);
                b.payType = Texts.clean(get(r, col, "급여구분"));
                b.unit = Texts.clean(get(r, col, "계약단위"));
                List<String> codes = new ArrayList<>();
                List<String> comps = new ArrayList<>();
                for (int k = 1; k <= 5; k++) {
                    String c = Texts.clean(get(r, col, "제품코드" + k)).replaceAll("\\D", "");
                    if (c.length() == 8) {
                        c = "0" + c;
                    }
                    if (Texts.isCode9(c)) {
                        codes.add(c);
                        comps.add(Texts.clean(get(r, col, "입찰선정회사" + k)).replace(",", " "));
                    }
                }
                b.candCodes = String.join(",", codes);
                b.candCompanies = Texts.cut(String.join(",", comps), 600);
            } else {
                b.ingredient = Texts.cut(Texts.clean(get(r, col, "약품명")), 500);
                String amount = Texts.clean(get(r, col, "함량"));
                String unit = Texts.clean(get(r, col, "단위"));
                b.spec = Texts.cut(amount.isEmpty() ? unit : (unit.isEmpty() ? amount : amount + "/" + unit), 200);
                b.groupName = Texts.clean(get(r, col, "구분"));
                b.toejang = "";
                b.formClass = "";
                b.efficacy = Texts.cut(Texts.clean(get(r, col, "효능분류")), 120);
                b.payType = Texts.clean(get(r, col, "급여"));
                b.unit = Texts.cut(unit, 40);
                b.productName = Texts.cut(Texts.clean(get(r, col, "제품명(한글)")), 300);
                b.company = Texts.cut(Texts.clean(get(r, col, "제약회사")), 200);
                b.candCodes = "";
                b.candCompanies = "";
            }
            b.groupName = Texts.cut(b.groupName, 100);
            res.rows.add(b);
        }
        if (res.rows.isEmpty()) {
            throw new BusinessException("읽은 품목이 없습니다. 내역서 양식을 확인하세요.");
        }
        return res;
    }

    private String get(Row r, Map<String, Integer> col, String name) {
        Integer i = col.get(Texts.key(name));
        if (i == null) {
            return "";
        }
        return text(r.getCell(i));
    }

    /** 숫자 코드(예: 653102471)는 소수점·지수 없이 문자열로 읽는다. 수식 칸은 계산된 값을 쓴다. */
    private String text(Cell c) {
        if (c == null) {
            return "";
        }
        CellType t = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        switch (t) {
            case NUMERIC:
                return new BigDecimal(c.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case STRING:
                return c.getRichStringCellValue().getString();
            case BOOLEAN:
                return String.valueOf(c.getBooleanCellValue());
            case BLANK:
                return "";
            default:
                return c.getCellType() == CellType.FORMULA ? "" : fmt.formatCellValue(c);
        }
    }
}
