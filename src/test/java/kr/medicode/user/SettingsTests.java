package kr.medicode.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/** 설정·계정(SCR-11, SET-001·002): 관리자만, 범위 검사, 바꾼 잠금 횟수가 로그인에 적용, 잠금 풀기, 감사 기록. 끝나면 되돌린다. */
@MedicodeTest
@Transactional
class SettingsTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SettingService settings;

    @Test
    void onlyAdminSeesSettings() throws Exception {
        mvc.perform(get("/settings").with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("로그인 실패 허용 횟수")))
                .andExpect(content().string(containsString("CHK-012")));
        mvc.perform(get("/settings").with(user("staff1").roles("STAFF"))).andExpect(status().isForbidden());
        mvc.perform(put("/api/settings").with(csrf()).with(user("approver1").roles("APPROVER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"login.max_fail\",\"value\":\"3\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void changedLimitLocksAccountAndAdminUnlocks() throws Exception {
        assertThat(settings.maxFailures()).isEqualTo(5);
        mvc.perform(put("/api/settings").with(csrf()).with(user("admin1").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"login.max_fail\",\"value\":\"3\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value(3));
        mvc.perform(put("/api/settings").with(csrf()).with(user("admin1").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"login.max_fail\",\"value\":\"99\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("3")));     // /app 에 사유가 보이게(허용 범위)
        mvc.perform(put("/api/settings").with(csrf()).with(user("admin1").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"mfds.cron\",\"value\":\"1\"}"))
                .andExpect(status().isBadRequest());
        assertThat(settings.maxFailures()).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT detail FROM audit_log WHERE action = 'SETTING_CHANGE' ORDER BY audit_id DESC LIMIT 1",
                String.class)).isEqualTo("로그인 실패 허용 횟수: 5회 → 3회");

        jdbc.update("INSERT INTO app_user (login_id, display_name, password_hash, role) VALUES ('lock-tester', '잠금 시험', 'x', 'STAFF')");
        for (int i = 0; i < 2; i++) {
            mvc.perform(formLogin("/login").user("lock-tester").password("wrong")).andExpect(redirectedUrl("/login?error=bad"));
        }
        // 잠기는 그 실패에서 바로 잠금 안내
        mvc.perform(formLogin("/login").user("lock-tester").password("wrong")).andExpect(redirectedUrl("/login?error=locked"));
        assertThat(jdbc.queryForObject("SELECT locked_until IS NOT NULL FROM app_user WHERE login_id = 'lock-tester'", Boolean.class))
                .isTrue();
        mvc.perform(formLogin("/login").user("lock-tester").password("wrong")).andExpect(redirectedUrl("/login?error=locked"));

        mvc.perform(post("/settings/accounts/lock-tester/unlock").with(csrf()).with(user("admin1").roles("ADMIN")))
                .andExpect(redirectedUrl("/settings"));
        assertThat(jdbc.queryForObject("SELECT failed_count FROM app_user WHERE login_id = 'lock-tester'", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'ACCOUNT_UNLOCK' AND target_id = 'lock-tester'",
                Integer.class)).isEqualTo(1);
    }
}
