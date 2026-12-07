package kr.medicode.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/**
 * Should 점검 규칙(MDC-017 CHK-006, MDC-018 CHK-010, MDC-019 CHK-012). 김형준 버전 판정 방식을 옮긴 것을
 * 작은 가짜 판(기준일 2092-08-31)·공고 두 개·품목 8개로 맞춘다.
 */
@MedicodeTest
@Transactional
@WithMockUser(username = "staff1", roles = "STAFF")
class CheckShouldRulesTests {

    @Autowired
    CheckService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    long versionId;

    void std(String std, String product, String name, String spec, String special) {
        jdbc.update("""
                INSERT INTO std_code (version_id, std_code, product_code, product_name, company, company_norm, spec,
                                      special_class, raw_line)
                VALUES (?, ?, ?, ?, '가짜제약', '가짜제약', ?, ?, '가짜 줄')""", versionId, std, product, name, spec, special);
    }

    void item(String hosp, String insCode, String spec, String group) {
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, spec, bid_group, ingredient, is_demo)
                VALUES (?, (SELECT notice_id FROM bid_notice WHERE notice_no = '99811'), ?, ?, ?, '가짜성분', TRUE)""",
                hosp, insCode, spec, group);
    }

    void row(String notice, String hosp, String raw, String insCode) {
        jdbc.update("""
                INSERT INTO bid_item (notice_id, row_no, hosp_code, ins_code_raw, ins_code)
                VALUES ((SELECT notice_id FROM bid_notice WHERE notice_no = ?),
                        (SELECT COALESCE(MAX(b.row_no), 0) + 1 FROM bid_item b
                          WHERE b.notice_id = (SELECT notice_id FROM bid_notice WHERE notice_no = ?)), ?, ?, ?)""",
                notice, notice, hosp, raw, insCode);
    }

    List<String> hits(String rule) {
        return jdbc.queryForList("""
                SELECT h.hosp_code FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id
                 WHERE c.rule_id = ? AND h.hosp_code LIKE 'STEST%' AND c.run_state <> 'RESOLVED' ORDER BY h.hosp_code""",
                String.class, rule);
    }

    Map<String, Object> result(String rule, String hosp) {
        return jdbc.queryForMap("""
                SELECT c.cause_value, c.priority_flag, JSON_VALUE(c.detail_json, '$.note') AS note
                  FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id
                 WHERE c.rule_id = ? AND h.hosp_code = ?""", rule, hosp);
    }

    @BeforeEach
    void data() {
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, row_count) VALUES ('2092-08-31', 'fake.csv', 8)");
        versionId = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2092-08-31'", Long.class);
        jdbc.update("""
                INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name) VALUES
                ('99811', '2092-04-21', 'REGULAR', 'REGULAR', 2092, '가짜1.xlsx'),
                ('99812', '2092-06-01', 'ADD', 'ADHOC', 2092, '가짜2.xlsx'),
                ('99810', '2091-04-02', 'REGULAR', 'REGULAR', 2091, '지난해.xlsx')""");

        std("8808100000025", "810000002", "가짜정", "10mg", null);
        std("8808100000032", "810000003", "가짜정", "10mg", null);
        std("8808200000014", "820000001", "마약정", "10mg", "마약");
        std("8808200000021", "820000002", "마약정", "10mg", "마약");
        std("8808200000038", "820000003", "향정정", "10mg", "향정");
        std("8808200000045", "820000004", "한외정", "10mg", "한외마약");
        std("8808300000013", "830000001", "가짜정500밀리그램", "500mg", null);
        std("8808300000020", "830000002", "가짜정", "1000mg", null);

        item("STEST01", "810000002", "10mg", "일반");          // 공고마다 다른 코드 → CHK-006
        row("99811", "STEST01", "810000001", "810000001");
        row("99812", "STEST01", "810000002", "810000002");
        item("STEST02", "810000003", "10mg", "일반");          // 같은 코드 · 빈칸은 비교에서 뺌 → 없음
        row("99811", "STEST02", "810000003", "810000003");
        row("99812", "STEST02", "", null);
        row("99810", "STEST02", "810000009", "810000009");     // 지난해 공고(연도별 비교용)의 다른 코드는 세지 않음
        item("STEST03", "820000001", "10mg", "일반");          // 심평원 마약, 병원 표시 없음 → CHK-010
        item("STEST04", "820000002", "10mg", "마약류");        // 둘 다 마약 → 없음
        item("STEST05", "820000003", "10mg", "마약");          // 병원만 마약, 심평원 향정 → CHK-010 참고
        item("STEST06", "820000004", "10mg", null);            // 한외마약 → 없음
        item("STEST07", "830000001", "250mg", "일반");         // 함량 숫자 안 겹침 → CHK-012
        item("STEST08", "830000002", "1,000mg", "일반");       // 쉼표만 다름 → 없음
    }

    @Test
    void findsShouldRules() throws Exception {
        CheckRunResult r = service.run("MANUAL", versionId);

        assertThat(hits("CHK-006")).containsExactly("STEST01");
        assertThat(result("CHK-006", "STEST01")).containsEntry("cause_value", "810000001 → 810000002");

        assertThat(hits("CHK-010")).containsExactly("STEST03", "STEST05");
        assertThat(result("CHK-010", "STEST03").get("priority_flag")).isNull();
        assertThat(result("CHK-010", "STEST05")).containsEntry("priority_flag", "INFO");
        assertThat((String) result("CHK-010", "STEST05").get("note")).contains("향정");

        assertThat(hits("CHK-012")).containsExactly("STEST07");
        assertThat(result("CHK-012", "STEST07")).containsEntry("cause_value", "830000001|250mg");

        assertThat(r.byRule()).containsKeys("CHK-006", "CHK-010", "CHK-012");

        // 다시 돌려도 같은 대상은 유지(KEEP), 화면에 새 칸이 보인다
        service.run("MANUAL", versionId);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id
                 WHERE h.hosp_code LIKE 'STEST%' AND c.rule_id IN ('CHK-006','CHK-010','CHK-012') AND c.run_state = 'KEEP'""",
                Integer.class)).isEqualTo(4);
        mvc.perform(get("/checks").param("rule", "CHK-006").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("공고별 '표준코드' 열 값")));
        mvc.perform(get("/checks").param("rule", "CHK-010").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("심평원은 마약인데 병원 입찰그룹에 마약 표시가 없음")));
    }
}
