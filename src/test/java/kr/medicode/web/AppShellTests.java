package kr.medicode.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import kr.medicode.MedicodeTest;

/** 시안 화면(/app): 로그인해야 열리고, 화면이 쓰는 사용자·역할·CSRF 정보를 알려 준다. */
@MedicodeTest
class AppShellTests {

    @Autowired
    MockMvc mvc;

    @Test
    void appRedirectsToShellPage() throws Exception {
        mvc.perform(get("/app").with(user("admin1").roles("ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "/app/index.html"));
    }

    @Test
    void meReturnsNameRolesAndCsrfToken() throws Exception {
        mvc.perform(get("/app/me").with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("admin1"))
                .andExpect(jsonPath("$.roles[0]").value("ADMIN"))
                .andExpect(jsonPath("$.csrfParam").value("_csrf"))
                .andExpect(jsonPath("$.csrfToken").isNotEmpty());
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get("/app/me")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/app/index.html")).andExpect(status().is3xxRedirection());
    }

    @Test
    void shellPageIsServedToLoggedInUser() throws Exception {
        mvc.perform(get("/app/index.html").with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void scriptAndStyleAreServedOnlyToLoggedInUser() throws Exception {
        mvc.perform(get("/app/js/app.js").with(user("admin1").roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/app/css/app.css").with(user("admin1").roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/app/js/app.js")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/app/css/app.css")).andExpect(status().is3xxRedirection());
    }

    @Test
    void meListsEveryRoleOfTheUser() throws Exception {
        mvc.perform(get("/app/me").with(user("approver1").roles("APPROVER", "STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(2))
                .andExpect(jsonPath("$.roles[?(@ == 'APPROVER')]").exists())
                .andExpect(jsonPath("$.roles[?(@ == 'STAFF')]").exists());
    }
}
