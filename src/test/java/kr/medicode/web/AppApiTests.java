package kr.medicode.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import kr.medicode.MedicodeTest;

/** 시안 화면(/app)이 쓰는 조회 API: 해마다 바뀐 양, 병원 영향 품목, 식약처 수집별 비교. 권한은 팀 화면과 같다. */
@MedicodeTest
class AppApiTests {

    @Autowired
    MockMvc mvc;

    @Test
    void yearStepsIsAdminOnlyAndReturnsAList() throws Exception {
        mvc.perform(get("/api/std/year-steps").with(user("a").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        mvc.perform(get("/api/std/year-steps").with(user("s").roles("STAFF")))
                .andExpect(status().isForbidden());
    }

    @Test
    void affectedItemsOfUnknownCompareIs404() throws Exception {
        mvc.perform(get("/api/std/compare/999999/affected").with(user("a").roles("ADMIN")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/std/compare/1/affected").with(user("s").roles("STAFF")))
                .andExpect(status().isForbidden());
    }

    @Test
    void mfdsStepsAndNewNoticesAreOpenToEveryRole() throws Exception {
        for (String role : new String[] {"STAFF", "APPROVER", "ADMIN"}) {
            mvc.perform(get("/api/mfds/steps").with(user("u").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isArray());
            mvc.perform(get("/api/mfds/fetches/1/new-notices").with(user("u").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isArray());
        }
    }

    @Test
    void anonymousIsRejected() throws Exception {
        mvc.perform(get("/api/mfds/steps")).andExpect(status().is3xxRedirection());
    }

    @Test
    void linkDetailsAreOpenToEveryRole() throws Exception {
        for (String role : new String[] {"STAFF", "APPROVER", "ADMIN"}) {
            mvc.perform(get("/api/links/details").with(user("u").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.packChecks").isArray())
                    .andExpect(jsonPath("$.nones").isArray());
        }
    }

    @Test
    void accountsAreAdminOnlyAndUnlockNeedsAnExistingLogin() throws Exception {
        mvc.perform(get("/api/accounts").with(user("a").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        mvc.perform(get("/api/accounts").with(user("s").roles("STAFF"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/accounts/nobody/unlock").with(user("a").roles("ADMIN")).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/accounts/nobody/unlock").with(user("s").roles("STAFF")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejudgeAndRematchAreForStaffAndAdminOnly() throws Exception {
        mvc.perform(post("/api/maker-changes/judge").with(user("s").roles("STAFF")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.judged").isNumber());
        mvc.perform(post("/api/maker-changes/judge").with(user("p").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/mfds/match").with(user("p").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
        int code = mvc.perform(post("/api/mfds/match").with(user("s").roles("STAFF")).with(csrf()))
                .andReturn().getResponse().getStatus();
        assertThat(code).as("담당자는 막히지 않는다(저장된 공지가 없으면 400 안내)").isIn(200, 400, 409);
    }
}
