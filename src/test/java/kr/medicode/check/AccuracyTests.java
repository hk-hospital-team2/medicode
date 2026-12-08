package kr.medicode.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/** 점검 정확도 측정(MDC-025): 가짜 판으로 모든 시나리오를 만들고, 규칙이 정답대로 나오는지와 DB를 바꾸지 않는지 */
@MedicodeTest
@Transactional
class AccuracyTests {

    @Autowired
    AccuracyService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    long v;

    void std(String product, String name, String spec, String special, String cancel, String transferEnd) {
        jdbc.update("""
                INSERT INTO std_code (version_id, std_code, product_code, product_name, company, company_norm, spec,
                                      special_class, cancel_date, transfer_end_date, raw_line)
                VALUES (?, ?, ?, ?, '가짜제약', '가짜제약', ?, ?, ?, ?, '가짜 줄')""",
                v, "880" + product + "1", product, name, spec, special, cancel, transferEnd);
    }

    @Test
    void everyScenarioComesOutAsExpected() throws Exception {
        jdbc.update("UPDATE std_code_version SET is_current = FALSE");
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, row_count, is_current) VALUES ('2094-08-31', 'fake.csv', 13, TRUE)");
        v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2094-08-31'", Long.class);
        for (int i = 1; i <= 7; i++) {
            std("94000000" + i, "가짜정", (10 * i) + "mg", i % 2 == 0 ? "해당사항없음" : null, null, null); // 실제 판의 일반 제품 표시
        }
        std("940000011", "마약정", "5mg", "마약", null, null);
        std("940000012", "마약정", "5mg", "마약", null, null);
        std("940000013", "한외정", "5mg", "한외마약", null, null);
        std("940000014", "향정정", "5mg", "향정", null, null);
        std("940000015", "취소정", "5mg", null, "2094-01-01", null);
        std("940000016", "옛정", "5mg", null, null, "2094-01-01");
        long resultsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM check_result", Long.class);

        AccuracyService.Report r = service.measure().orElseThrow();

        assertThat(r.skipped()).isEmpty();
        assertThat(r.items()).hasSize(16);
        assertThat(r.items()).allSatisfy(i -> assertThat(i.ok()).as(i.scenario().title() + " " + i.detected()).isTrue());
        assertThat(r.fp()).isZero();
        assertThat(r.fn()).isZero();
        assertThat(r.rules()).filteredOn(x -> x.ruleId().equals("CHK-005")).singleElement()
                .satisfies(x -> assertThat(x.tp()).isEqualTo(2));
        assertThat(r.rules()).filteredOn(x -> x.ruleId().equals("CHK-010")).singleElement()
                .satisfies(x -> assertThat(x.recall()).isEqualTo("100%"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM check_result", Long.class)).isEqualTo(resultsBefore);

        mvc.perform(get("/checks/accuracy").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ZDEMO-01")))
                .andExpect(content().string(containsString("정답대로 나온 품목")));
    }
}
