package kr.medicode.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/**
 * 부서 보고용 1쪽 요약: 이번 주 처리·승인 건수가 감사 이력과 맞는지, 오래 걸린 우선 검토가 처음 걸린 날 순으로 나오는지,
 * 화면에 결재란 머리가 붙는지. 다른 시험이 남긴 행에 기대지 않게 '더해진 만큼'으로 본다.
 */
@MedicodeTest
@Transactional
class ReportTests {

    @Autowired
    DashboardService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    void audit(String action, String at) {
        jdbc.update("INSERT INTO audit_log (occurred_at, actor_login, action) VALUES (" + at + ", 'staff1', ?)", action);
    }

    @Test
    void countsThisWeekAndListsOldestUrgent() throws Exception {
        LocalDateTime monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
        // 서비스는 같은 트랜잭션에서 한 번만 부른다(MyBatis가 같은 조회를 캐시함). '전'은 SQL로 직접 센다
        java.util.function.Function<String, Integer> count = a -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE action = ? AND occurred_at >= ?", Integer.class, a, monday);
        ReportViews.WeekCounts before = new ReportViews.WeekCounts(count.apply("CHECK_HANDLE"),
                count.apply("PROPOSAL_CREATE"), count.apply("PROPOSAL_APPROVE"), count.apply("PROPOSAL_REJECT"));
        audit("CHECK_HANDLE", "NOW()");
        audit("CHECK_HANDLE", "NOW()");
        audit("PROPOSAL_APPROVE", "NOW()");
        audit("PROPOSAL_REJECT", "NOW()");
        audit("CHECK_HANDLE", "NOW() - INTERVAL 40 DAY");   // 지난 달 → 세지 않음
        ReportViews.WeekCounts after = service.weekCounts(monday);
        assertThat(after.handled() - before.handled()).isEqualTo(2);
        assertThat(after.approved() - before.approved()).isEqualTo(1);
        assertThat(after.rejected() - before.rejected()).isEqualTo(1);
        assertThat(after.proposed()).isEqualTo(before.proposed());

        jdbc.update("INSERT INTO std_code_version (base_date, file_name, is_current) VALUES ('2094-01-31', 't.csv', FALSE)");
        long v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2094-01-31'", Long.class);
        jdbc.update("""
                INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name)
                VALUES ('TREP1', '2094-01-01', 'REGULAR', 'REGULAR', 2094, '가짜.xlsx')""");
        jdbc.update("INSERT INTO check_run (trigger_type, version_id, started_at) VALUES ('LOAD', ?, '2000-01-03 09:00:00')", v);
        long run = jdbc.queryForObject("SELECT MAX(run_id) FROM check_run", Long.class);
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ingredient, is_demo)
                VALUES ('TREP-OLD', (SELECT notice_id FROM bid_notice WHERE notice_no = 'TREP1'), 'Oldium', TRUE)""");
        jdbc.update("""
                INSERT INTO check_result (rule_id, item_id, cause_value, priority_flag, first_run_id, last_run_id, status, is_demo)
                VALUES ('CHK-003', (SELECT item_id FROM hospital_item WHERE hosp_code = 'TREP-OLD'), '가짜', 'URGENT', ?, ?, 'OPEN', TRUE)""",
                run, run);

        ReportViews.Aging oldest = service.oldestUrgent(10).get(0);
        assertThat(oldest.hospCode()).isEqualTo("TREP-OLD");
        assertThat(oldest.days()).isEqualTo(java.time.temporal.ChronoUnit.DAYS.between(LocalDate.of(2000, 1, 3), LocalDate.now()));

        mvc.perform(get("/reports/summary").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("약품 품목 마스터 점검 요약")))
                .andExpect(content().string(containsString("TREP-OLD")))
                .andExpect(content().string(containsString(oldest.days() + "일째")))
                .andExpect(content().string(containsString("sign-box")));     // 인쇄 결재란
    }
}
