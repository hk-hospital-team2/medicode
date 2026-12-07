package kr.medicode.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/** 점검 결과 경과 일수: 미처리는 처음 걸린 날부터 며칠째인지 보이고, '오래 걸린 것부터'로 정렬된다. 처리한 것은 세지 않는다 */
@MedicodeTest
@Transactional
class CheckAgingTests {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    long run(String startedAt, long v) {
        jdbc.update("INSERT INTO check_run (trigger_type, version_id, started_at) VALUES ('LOAD', ?, ?)", v, startedAt);
        return jdbc.queryForObject("SELECT MAX(run_id) FROM check_run", Long.class);
    }

    void result(String hosp, long firstRun, long lastRun) {
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ingredient, is_demo)
                VALUES (?, (SELECT notice_id FROM bid_notice WHERE notice_no = 'TAGE1'), 'Agium', TRUE)""", hosp);
        jdbc.update("""
                INSERT INTO check_result (rule_id, item_id, cause_value, priority_flag, first_run_id, last_run_id, status, is_demo)
                VALUES ('CHK-003', (SELECT item_id FROM hospital_item WHERE hosp_code = ?), '가짜', 'URGENT', ?, ?, 'OPEN', TRUE)""",
                hosp, firstRun, lastRun);
    }

    @Test
    void showsDaysOpenAndSortsOldestFirst() throws Exception {
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, is_current) VALUES ('2095-01-31', 't.csv', FALSE)");
        long v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2095-01-31'", Long.class);
        jdbc.update("""
                INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name)
                VALUES ('TAGE1', '2095-01-01', 'REGULAR', 'REGULAR', 2095, '가짜.xlsx')""");
        String tenDaysAgo = LocalDate.now().minusDays(10) + " 09:00:00";
        long old = run(tenDaysAgo, v);
        long now = run(LocalDateTime.now().withNano(0).toString().replace('T', ' '), v);
        result("TAGE-A", now, now);     // 오늘 걸림
        result("TAGE-B", old, now);     // 10일 전 처음 걸리고 오늘 다시 유지

        String page = mvc.perform(get("/checks").param("rule", "CHK-003").with(user("staff1").roles("STAFF")))
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("10일째").contains("0일째");
        assertThat(page.indexOf("TAGE-A")).isLessThan(page.indexOf("TAGE-B"));     // 기본: 원내코드 순

        String oldest = mvc.perform(get("/checks").param("rule", "CHK-003").param("oldest", "true")
                        .with(user("staff1").roles("STAFF")))
                .andReturn().getResponse().getContentAsString();
        assertThat(oldest.indexOf("TAGE-B")).isLessThan(oldest.indexOf("TAGE-A"));

        // 처리했거나 해소된 것은 경과를 세지 않는다
        var done = new CheckViews.ResultRow(1L, "CHK-003", 1L, "", "x", null, "URGENT", "KEEP", "DONE", "X", null, null,
                null, null, false, null, null, null, LocalDateTime.now().minusDays(3));
        assertThat(done.openDays()).isNull();
        var open = new CheckViews.ResultRow(1L, "CHK-003", 1L, "", "x", null, "URGENT", "KEEP", "OPEN", "X", null, null,
                null, null, false, null, null, null, LocalDateTime.now().minusDays(3));
        assertThat(open.openDays()).isEqualTo(3L);
    }
}
