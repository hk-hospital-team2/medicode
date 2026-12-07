package kr.medicode.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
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
                .andExpect(jsonPath("$.hospital").value("일산병원 공개 자료를 모델로 한 가상 병원"))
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
    void shellLinksToScreensItHasNoTabFor() throws Exception {
        // 자동 연결(시연 ③)·바깥 변경(시연 ⑧) 등 /app 에 탭이 없는 기능은 기존 화면으로 열고, 기존 화면에서 /app 으로 돌아온다
        mvc.perform(get("/app/index.html").with(user("admin1").roles("ADMIN")))
                .andExpect(content().string(Matchers.allOf(Matchers.containsString("href=\"/links\""),
                        Matchers.containsString("href=\"/bids/years\""), Matchers.containsString("href=\"/std/search\""),
                        Matchers.containsString("href=\"/external\""))));
        mvc.perform(get("/links").with(user("admin1").roles("ADMIN")))
                .andExpect(content().string(Matchers.containsString("class=\"to-app\" href=\"/app\"")));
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
