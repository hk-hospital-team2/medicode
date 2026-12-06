package kr.medicode.external;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.http.HttpStatus;

import kr.medicode.external.MakerChangeViews.Parsed;
import kr.medicode.external.MakerChangeViews.ParsedRow;
import kr.medicode.item.BidExcelReader;

/**
 * 병원 게시판의 제조사 변경 안내 엑셀(MDC-021)을 읽는다. 첫 시트의 위 10줄 안에서 '보험코드'가 두 번 나오는 머리글 줄을 찾고,
 * 그 위 줄의 '변경 후'·'변경 전' 글자로 어느 쪽이 어느 묶음인지 정한다. 각 묶음은 보험코드 → 약품명 → 제약회사 순서.
 * 보험코드는 8자리면 앞에 0을 붙여 9자리로(MDC-029). 두 코드 중 하나라도 9자리가 아니면 그 행은 저장하지 않고 까닭을 남긴다.
 */
public final class MakerChangeReader {

    static final String CODE = "보험코드";
    private static final int HEADER_SEARCH_ROWS = 10;

    private MakerChangeReader() {
    }

    public static Parsed read(InputStream in) {
        try (Workbook wb = WorkbookFactory.create(in)) {
            return read(wb.getSheetAt(0));
        } catch (IOException | RuntimeException e) {
            throw new MakerChangeException(HttpStatus.BAD_REQUEST,
                    "엑셀 파일(xlsx)로 읽을 수 없습니다. 병원 게시판에서 받은 제조사 변경 안내 파일을 그대로 올려 주세요.", List.of());
        }
    }

    static Parsed read(Sheet sheet) {
        for (int i = 1; i <= Math.min(sheet.getLastRowNum(), HEADER_SEARCH_ROWS - 1); i++) {
            Row header = sheet.getRow(i);
            List<Integer> codes = indexes(header, CODE);
            if (codes.size() < 2) {
                continue;
            }
            Row labels = sheet.getRow(i - 1);
            Integer newCol = null, oldCol = null;
            for (int c : codes) {
                String label = labelAt(labels, c);
                String l = label == null ? "" : label.replace(" ", "");
                if (l.contains("변경후")) {
                    newCol = c;
                } else if (l.contains("변경전")) {
                    oldCol = c;
                }
            }
            if (newCol == null || oldCol == null) {
                return new Parsed(List.of(), List.of((i + 1) + "번째 줄(머리글) 위에서 '변경 후'·'변경 전' 묶음 이름을 찾지 못했습니다."));
            }
            return rows(sheet, i, header, newCol, oldCol);
        }
        return new Parsed(List.of(), List.of("위 " + HEADER_SEARCH_ROWS + "줄 안에 '보험코드' 열이 두 번 나오는 머리글 줄이 없습니다. 제조사 변경 안내 파일이 맞는지 확인하세요."));
    }

    private static Parsed rows(Sheet sheet, int headerIdx, Row header, int newCol, int oldCol) {
        int newName = after(header, newCol, "약품명"), newCompany = after(header, newCol, "제약회사");
        int oldName = after(header, oldCol, "약품명"), oldCompany = after(header, oldCol, "제약회사");
        int noCol = indexes(header, "NO").stream().findFirst().orElse(-1);
        List<ParsedRow> out = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (int i = headerIdx + 1; i <= sheet.getLastRowNum(); i++) {
            Row r = sheet.getRow(i);
            if (r == null) {
                continue;
            }
            String rawNew = text(r, newCol), rawOld = text(r, oldCol);
            if (rawNew == null && rawOld == null) {
                continue;
            }
            String insNew = BidExcelReader.insCode(rawNew), insOld = BidExcelReader.insCode(rawOld);
            if (insNew == null || insOld == null) {
                problems.add((i + 1) + "행: 보험코드가 9자리 숫자가 아님(변경 후 '" + rawNew + "', 변경 전 '" + rawOld + "')");
                continue;
            }
            out.add(new ParsedRow(i + 1, text(r, noCol), insNew, cut(text(r, newName), 300), cut(text(r, newCompany), 100),
                    insOld, cut(text(r, oldName), 300), cut(text(r, oldCompany), 100)));
        }
        return new Parsed(List.copyOf(out), List.copyOf(problems));
    }

    private static List<Integer> indexes(Row row, String name) {
        List<Integer> out = new ArrayList<>();
        if (row == null) {
            return out;
        }
        for (Cell c : row) {
            String v = BidExcelReader.text(c);
            if (v != null && v.replace(" ", "").equalsIgnoreCase(name)) {
                out.add(c.getColumnIndex());
            }
        }
        return out;
    }

    /** 묶음 이름은 병합 셀이라 첫 칸에만 있다: c 에서 왼쪽으로 처음 나오는 글자 */
    private static String labelAt(Row labels, int c) {
        if (labels == null) {
            return null;
        }
        for (int k = c; k >= 0; k--) {
            String v = BidExcelReader.text(labels.getCell(k));
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    /** from 다음 칸부터 이름에 word 가 들어간 첫 열(다음 '보험코드' 전까지). 없으면 -1 */
    private static int after(Row header, int from, String word) {
        for (int k = from + 1; k <= header.getLastCellNum(); k++) {
            String v = BidExcelReader.text(header.getCell(k));
            if (v == null) {
                continue;
            }
            if (v.replace(" ", "").equals(CODE)) {
                return -1;
            }
            if (v.contains(word)) {
                return k;
            }
        }
        return -1;
    }

    private static String text(Row r, int idx) {
        return idx < 0 ? null : BidExcelReader.text(r.getCell(idx));
    }

    private static String cut(String v, int max) {
        return v == null || v.length() <= max ? v : v.substring(0, max);
    }
}
