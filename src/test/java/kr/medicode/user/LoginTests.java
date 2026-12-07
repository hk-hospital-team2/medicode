package kr.medicode.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import kr.medicode.MedicodeTest;

/** 로그인·잠금·역할별 접근(MDC-001, MDC-002). */
@MedicodeTest
class LoginTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void demoUserCanLogIn() throws Exception {
        mvc.perform(formLogin("/login").user("staff1").password(MedicodeTest.DEMO_PASSWORD))
                .andExpect(redirectedUrl("/app"));
    }

    @Test
    void wrongPasswordIsCountedAndAudited() throws Exception {
        mvc.perform(formLogin("/login").user("approver1").password("wrong-password"))
                .andExpect(redirectedUrl("/login?error=bad"));

        assertThat(jdbc.queryForObject(
                "SELECT failed_count FROM app_user WHERE login_id = 'approver1'", Integer.class)).isPositive();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE action = 'LOGIN_FAIL' AND actor_login = 'approver1'",
                Integer.class)).isPositive();
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get("/")).andExpect(redirectedUrl("/login"));
    }

    @Test
    void staffCannotOpenAdminPages() throws Exception {
        mvc.perform(get("/admin/audit").with(user("staff1").roles("STAFF")))
                .andExpect(status().isForbidden());
    }
}
