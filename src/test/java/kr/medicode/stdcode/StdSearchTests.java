package kr.medicode.stdcode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/** 표준코드 검색(MDC-005). 시험 데이터는 직접 만든 가짜 코드이고, 시험이 끝나면 되돌린다. */
@MedicodeTest
@Transactional
class StdSearchTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    StdSearchService service;

    /** 판 하나를 만들고 현재 판으로 둔다. */
    long version(String baseDate, boolean current) {
        if (current) {
            jdbc.update("UPDATE std_code_version SET is_current = FALSE");
        }
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, row_count, is_current) VALUES (?, 'test.csv', 0, ?)",
                baseDate, current);
        return jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = ?", Long.class, baseDate);
    }

    void row(long versionId, String stdCode, String productCode, String name, String company, String cancelDate) {
        jdbc.update("""
                INSERT INTO std_code (version_id, std_code, rep_code, product_code, item_seq, product_name, company,
                                      company_norm, spec, cancel_date, raw_line)
                VALUES (?, ?, ?, ?, '199900001', ?, ?, REPLACE(REPLACE(?, '(주)', ''), ' ', ''), '10mg', ?, '가짜 원본 줄')
                """, versionId, stdCode, stdCode.substring(0, 12) + "0", productCode, name, company, company, cancelDate);
    }

    @Test
    void findsByNineDigitInsuranceCodeAndKeepsLeadingZero() {
        long v = version("2099-01-31", true);
        row(v, "8800123456781", "012345678", "가짜시험정10밀리그램", "(주)가짜제약", null);
        row(v, "8800999999991", "099999999", "다른가짜정", "다른제약", null);

        StdSearchPage page = service.search("012345678", 1);
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.rows().get(0).productCode()).isEqualTo("012345678");

        // 표준코드 앞자리, 사이 공백·붙임표가 있어도 찾는다
        assertThat(service.search("880012", 1).total()).isEqualTo(1);   // 6자리
        assertThat(service.search(" 0123-45678 ", 1).total()).isEqualTo(1);

        // 너무 짧은 코드는 검색하지 않고 안내한다(31만 행 거의 전부가 걸림)
        assertThat(service.search("012", 1).hint()).contains("4자리");
        assertThat(service.search("88001", 1).hint()).contains("6자리");
        assertThat(service.search("88001", 1).rows()).isEmpty();
    }

    @Test
    void findsByRepresentativeCodeNineDigits() {
        long v = version("2099-01-31", true);
        jdbc.update("""
                INSERT INTO std_code (version_id, std_code, rep_code, product_code, item_seq, product_name, company,
                                      company_norm, spec, raw_line)
                VALUES (?, '8800123456781', '8800777777770', NULL, '199900001', '가짜대표정', '가짜제약', '가짜제약', '10mg', '가짜')
                """, v);
        assertThat(service.search("077777777", 1).total()).isEqualTo(1);   // 대표코드 9자리
    }

    @Test
    void findsByPartOfProductOrCompanyName() {
        long v = version("2099-01-31", true);
        row(v, "8800123456781", "012345678", "가짜시험정10밀리그램", "(주)가짜제약", null);
        row(v, "8800999999991", "099999999", "다른가짜정", "다른제약", null);

        assertThat(service.search("시험정", 1).rows()).extracting(StdSearchRow::productCode).containsExactly("012345678");
        assertThat(service.search("가짜제약", 1).total()).isEqualTo(1);
        assertThat(service.search("가짜", 1).total()).isEqualTo(2);
    }

    @Test
    void searchesOnlyTheCurrentVersion() {
        long old = version("2098-12-31", false);
        row(old, "8800123456781", "012345678", "옛판에만있는정", "가짜제약", null);
        long v = version("2099-01-31", true);
        row(v, "8800999999991", "099999999", "새판정", "다른제약", null);

        StdSearchPage page = service.search("옛판에만", 1);
        assertThat(page.version().versionId()).isEqualTo(v);
        assertThat(page.total()).isZero();
    }

    @Test
    void codesStillInUseComeFirstAndNineDigitCodeIsShown() {
        long v = version("2099-01-31", true);
        row(v, "8800111111111", null, "가나다정렬정", "가짜제약", "2098-05-01");   // 취소됨, 이름은 앞
        row(v, "8800222222222", null, "하하정렬정", "가짜제약", null);

        StdSearchPage page = service.search("정렬정", 1);
        assertThat(page.rows()).extracting(StdSearchRow::productName).containsExactly("하하정렬정", "가나다정렬정");
        assertThat(page.rows().get(0).std9()).isEqualTo("022222222");   // 제품코드가 없어도 9자리 보험코드
        assertThat(page.rows().get(0).productCode()).isNull();
    }

    @Test
    void likeWildcardsAreSearchedAsPlainText() {
        long v = version("2099-01-31", true);
        row(v, "8800123456781", "012345678", "가짜시험정", "가짜제약", null);

        assertThat(service.search("%", 1).total()).isZero();
        assertThat(service.search("_", 1).total()).isZero();
    }

    @Test
    void pagesOfOneHundredRows() {
        long v = version("2099-01-31", true);
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            String n = String.format("%05d", i);
            rows.add(new Object[] {v, "88001" + n + "001", "01" + n + "00", "페이지가짜정" + n});
        }
        jdbc.batchUpdate("INSERT INTO std_code (version_id, std_code, product_code, product_name, raw_line) VALUES (?, ?, ?, ?, '가짜')",
                rows);

        StdSearchPage first = service.search("페이지가짜정", 1);
        assertThat(first.total()).isEqualTo(101);
        assertThat(first.rows()).hasSize(100);
        assertThat(first.totalPages()).isEqualTo(2);
        assertThat(service.search("페이지가짜정", 2).rows()).hasSize(1);
    }

    @Test
    void screenShowsResultsDetailAndNoResultMessage() throws Exception {
        long v = version("2099-01-31", true);
        row(v, "8800123456781", "012345678", "가짜시험정10밀리그램", "(주)가짜제약", "2099-01-15");
        long id = jdbc.queryForObject("SELECT std_id FROM std_code WHERE std_code = '8800123456781'", Long.class);

        mvc.perform(get("/std/search").param("q", "012345678").param("id", String.valueOf(id))
                        .with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("가짜시험정10밀리그램")))
                .andExpect(content().string(containsString("880012345678" + "0")))   // 대표코드(상세)
                .andExpect(content().string(containsString("2099-01-15")))            // 취소일자
                .andExpect(content().string(containsString("2099-01-31")));           // 기준일

        mvc.perform(get("/std/search").param("q", "없는약이름").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("맞는 표준코드가 이 판에 없습니다")))
                .andExpect(content().string(not(containsString("가짜시험정10밀리그램"))));
    }

    @Test
    void screenExplainsWhenNothingIsLoaded() throws Exception {
        jdbc.update("UPDATE std_code_version SET is_current = FALSE");
        mvc.perform(get("/std/search").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("아직 적재된 표준코드 판이 없습니다")));
    }

    @Test
    void apiReturnsCodesAsStrings() throws Exception {
        long v = version("2099-01-31", true);
        row(v, "8800123456781", "012345678", "가짜시험정", "가짜제약", null);

        mvc.perform(get("/api/std/search").param("q", "0123").with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.rows[0].productCode").value("012345678"));
    }

    @Test
    void loginIsRequired() throws Exception {
        mvc.perform(get("/std/search")).andExpect(status().is3xxRedirection());
    }
}
