package kr.medicode.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import kr.medicode.MedicodeTest;

/** 이력·작업 기록(SCR-10, HIST-001~003, MDC-022): 모든 역할이 조회만 하고, 작업 기록은 관리자만, 권한 거부도 남는다. */
@MedicodeTest
class HistoryTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    AuditService audit;

    @Autowired
    AuditQueryService query;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void everyRoleSeesHistoryAndCanFilter() throws Exception {
        audit.recordAs("hist-tester", "LOGIN_FAIL", "이력 시험 HIST-MARK", "10.0.0.9");

        for (String[] u : new String[][] {{"staff1", "STAFF"}, {"approver1", "APPROVER"}, {"admin1", "ADMIN"}}) {
            mvc.perform(get("/history").param("target", "HIST-MARK").with(user(u[0]).roles(u[1])))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("이력 시험 HIST-MARK")))
                    .andExpect(content().string(containsString("로그인 실패")));
        }

        mvc.perform(get("/api/audit").param("user", "hist-tester").param("action", "LOGIN_FAIL")
                        .with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.rows[0].detail").value("이력 시험 HIST-MARK"))
                .andExpect(jsonPath("$.rows[0].clientIp").value("10.0.0.9"));

        // 기간 밖이면 안 나온다. 끝일이 시작일보다 앞이어도 바꿔서 본다
        LocalDate today = LocalDate.now();
        assertThat(query.logs(AuditQueryService.filter("hist-tester", null, today.minusDays(3), today.minusDays(2), null), 1)
                .total()).isZero();
        assertThat(query.logs(AuditQueryService.filter("hist-tester", null, today, today.minusDays(1), null), 1)
                .total()).isEqualTo(1);
    }

    @Test
    void jobsAreForAdminAndDenialIsRecorded() throws Exception {
        mvc.perform(get("/api/jobs").with(user("admin1").roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/history").with(user("admin1").roles("ADMIN")))
                .andExpect(content().string(containsString("작업 기록")));
        mvc.perform(get("/history").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(not(containsString("작업 기록 <span"))));

        long before = deniedCount();
        mvc.perform(get("/api/jobs").with(user("staff1").roles("STAFF"))).andExpect(status().isForbidden());
        assertThat(deniedCount()).isEqualTo(before + 1);
        assertThat(jdbc.queryForObject("SELECT detail FROM audit_log WHERE action = 'ACCESS_DENIED' AND target_type = 'URL'"
                + " ORDER BY audit_id DESC LIMIT 1", String.class)).isEqualTo("GET /api/jobs");
    }

    @Test
    void thereIsNoWayToChangeHistory() throws Exception {
        mvc.perform(delete("/api/audit").with(csrf()).with(user("admin1").roles("ADMIN")))
                .andExpect(status().isMethodNotAllowed());
    }

    private long deniedCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'ACCESS_DENIED' AND target_type = 'URL'"
                + " AND actor_login = 'staff1'", Long.class);
    }
}
