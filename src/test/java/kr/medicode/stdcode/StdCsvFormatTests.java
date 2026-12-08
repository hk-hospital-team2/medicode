package kr.medicode.stdcode;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** 표준코드 CSV 한 줄 → 적재 행(MDC-003, MDC-029). DB 없이 도는 단위 시험. 값은 직접 만든 가짜다. */
class StdCsvFormatTests {

    static final String HEADER = String.join(",", StdCsvFormat.HEADER);

    /** 22열 가짜 줄. 심평원 파일처럼 코드 뒤에 공백을 붙인다. */
    static String line(String name, String company, String itemSeq, String rep, String std, String product,
                       String cancel, String transferEnd, String special) {
        return String.join(",", name, company, "10mg/1정", "1", "정제", "병", itemSeq + " ", "2001-01-01", "전문",
                rep + " ", std + " ", product, "", "\"비고, 쉼표 포함\"", cancel, "", transferEnd, "N", "", "", special,
                "바코드");
    }

    @Test
    void checkCodesSkipsBrokenLineInsteadOfFailing() throws Exception {
        String ok = line("가짜정", "가짜제약", "200000001", "8806400000017", "8806400000017", "640000001", "", "", "");
        String broken = "가짜\"정,따옴표가 안 닫힘,\"끝";
        assertThat(StdCsvFormat.checkCodes(new java.io.StringReader(String.join("\n", HEADER, ok, broken, ok)))).isEmpty();
        // 깨진 줄이 있어도 엑셀로 망가진 코드(뒤 7자리 0)는 여전히 잡는다
        String excel = line("가짜정", "가짜제약", "200000001", "8806400000000", "8806400000000", "640000001", "", "", "");
        assertThat(StdCsvFormat.checkCodes(new java.io.StringReader(String.join("\n", HEADER, broken, excel, excel, ok))))
                .singleElement().asString().contains("8806400000000");
    }

    @Test
    void headerMustMatchExactly() {
        assertThat(StdCsvFormat.checkHeader(HEADER)).isEmpty();
        assertThat(StdCsvFormat.checkHeader("﻿" + HEADER)).isEmpty();

        List<String> renamed = new ArrayList<>(StdCsvFormat.HEADER);
        renamed.set(10, "표준 코드");
        assertThat(StdCsvFormat.checkHeader(String.join(",", renamed)))
                .singleElement().asString().contains("11번째 열", "표준 코드", "표준코드");

        List<String> shorter = StdCsvFormat.HEADER.subList(0, 21);
        assertThat(StdCsvFormat.checkHeader(String.join(",", shorter))).first().asString().contains("21개", "22개");
        assertThat(StdCsvFormat.checkHeader(null)).isNotEmpty();

        List<String> older = new ArrayList<>(StdCsvFormat.HEADER);     // 2023-10-30판 열 이름
        older.set(8, "전문_일반");
        older.set(19, "ATC코드");
        assertThat(StdCsvFormat.checkHeader(String.join(",", older))).isEmpty();
        older.set(10, "ATC코드");                                         // 쓰는 열 자리에는 받지 않음
        assertThat(StdCsvFormat.checkHeader(String.join(",", older))).isNotEmpty();
    }

    @Test
    void trimsCodesPadsProductCodeAndKeepsRawLine() {
        String raw = line("가짜정", "(주)가짜 제약", "199900001", "8800123400001", "8800123456789", "12345678", "", "", "해당사항없음");
        StdCodeLoadRow row = StdCsvFormat.toRow(7, new StdCsvLine(2, raw));

        assertThat(row.versionId()).isEqualTo(7);
        assertThat(row.stdCode()).isEqualTo("8800123456789");
        assertThat(row.repCode()).isEqualTo("8800123400001");
        assertThat(row.itemSeq()).isEqualTo("199900001");
        assertThat(row.productCode()).isEqualTo("012345678");       // 8자리 → 앞에 0
        assertThat(row.company()).isEqualTo("(주)가짜 제약");
        assertThat(row.companyNorm()).isEqualTo("가짜제약");
        assertThat(row.specialClass()).isEqualTo("해당사항없음");
        assertThat(row.rawLine()).isEqualTo(raw);                    // 원본 줄 그대로
    }

    @Test
    void readsBothDateFormatsAndTreatsNoEndAsNull() {
        StdCodeLoadRow a = StdCsvFormat.toRow(1, new StdCsvLine(2,
                line("가짜정", "가짜", "199900001", "8800123400001", "8800123456789", "", "2025-03-02", "9999-12-31", "")));
        assertThat(a.cancelDate()).isEqualTo(LocalDate.of(2025, 3, 2));
        assertThat(a.transferEndDate()).isNull();
        assertThat(a.productCode()).isNull();                        // 제품코드가 빈 행이 많다
        assertThat(a.specialClass()).isNull();

        StdCodeLoadRow b = StdCsvFormat.toRow(1, new StdCsvLine(3,
                line("가짜정", "가짜", "199900001", "8800123400001", "8800123456789", "012345678", "", "20260630", "")));
        assertThat(b.transferEndDate()).isEqualTo(LocalDate.of(2026, 6, 30));

        // 원본에 있는 없는 날짜(11월 31일)는 그 달 마지막 날로 맞추고 행은 살린다
        StdCodeLoadRow c = StdCsvFormat.toRow(1, new StdCsvLine(4,
                line("가짜정", "가짜", "199900001", "8800123400001", "8800123456789", "", "", "20111131", "")));
        assertThat(c.transferEndDate()).isEqualTo(LocalDate.of(2011, 11, 30));
    }

    @Test
    void skipsRowsThatCannotBeStored() {
        // 표준코드가 13자리 숫자가 아님
        assertThat(StdCsvFormat.toRow(1, new StdCsvLine(2,
                line("가짜정", "가짜", "199900001", "8800123400001", "88001234567", "", "", "", "")))).isNull();
        // 날짜가 틀림
        assertThat(StdCsvFormat.toRow(1, new StdCsvLine(2,
                line("가짜정", "가짜", "199900001", "8800123400001", "8800123456789", "", "2025-13-40", "", "")))).isNull();
        // 열 개수가 다름
        assertThat(StdCsvFormat.toRow(1, new StdCsvLine(2, "가짜정,가짜"))).isNull();
        // 상품명이 비어 있음
        assertThat(StdCsvFormat.toRow(1, new StdCsvLine(2,
                line("", "가짜", "199900001", "8800123400001", "8800123456789", "", "", "", "")))).isNull();
    }

    @Test
    void guessesBaseDateFromFileName() {
        assertThat(StdLoadService.guessBaseDate("std_code_20260831.csv")).contains(LocalDate.of(2026, 8, 31));
        assertThat(StdLoadService.guessBaseDate("의약품표준코드_2025-10-31.csv")).contains(LocalDate.of(2025, 10, 31));
        assertThat(StdLoadService.guessBaseDate("std_code.csv")).isEmpty();
        assertThat(StdLoadService.guessBaseDate("x_20261399.csv")).isEmpty();
    }

    @Test
    void normalizesCompanyNames() {
        assertThat(CompanyNames.normalize("㈜가짜제약")).isEqualTo("가짜제약");
        assertThat(CompanyNames.normalize("가짜제약 주식회사")).isEqualTo("가짜제약");
        assertThat(CompanyNames.normalize("(유)가짜. 제약")).isEqualTo("가짜제약");
        assertThat(CompanyNames.normalize("(주)")).isNull();
        assertThat(CompanyNames.normalize("사노피-아벤티스코리아(주)")).isEqualTo("사노피아벤티스코리아");   // 붙임표(I-19)
        assertThat(CompanyNames.normalize("Fake Pharma, Inc.")).isEqualTo("fakepharmainc");          // 쉼표·소문자
        assertThat(CompanyNames.normalize("가짜(한국)제약")).isEqualTo("가짜(한국)제약");               // 다른 괄호는 둠
        assertThat(CompanyNames.same("한국가짜제약", "(주)가짜제약")).isTrue();                        // 한쪽이 다른 쪽을 포함
        assertThat(CompanyNames.same("가짜제약", "다른제약")).isFalse();
        assertThat(CompanyNames.same(null, "가짜제약")).isFalse();
    }

    @Test
    void decodesHtmlTextInProductName() {
        assertThat(StdCsvFormat.htmlText("&nbsp;가짜&nbsp;정&nbsp;&nbsp;10mg")).isEqualTo("가짜 정 10mg");
        assertThat(StdCsvFormat.htmlText("가짜엑스(20-&gt;1)")).isEqualTo("가짜엑스(20->1)");
        assertThat(StdCsvFormat.htmlText("A&amp;B")).isEqualTo("A&B");
        assertThat(StdCsvFormat.htmlText("  가짜정  ")).isEqualTo("가짜정");
        assertThat(StdCsvFormat.htmlText(null)).isEmpty();
    }
}
