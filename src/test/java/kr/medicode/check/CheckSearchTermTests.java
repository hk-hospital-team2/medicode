package kr.medicode.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import kr.medicode.MedicodeTest;

/** 점검 결과 검색어: 화면에는 적은 그대로 돌려주고, LIKE 이스케이프는 SQL에 넘길 때 한 번만 한다(다음 쪽·처리 뒤·CSV에서 두 번 바뀌지 않게) */
@MedicodeTest
class CheckSearchTermTests {

    @Autowired
    MockMvc mvc;

    @Test
    void searchTermIsShownAsTypedNotEscaped() throws Exception {
        String page = mvc.perform(get("/checks").param("q", " 5%_ ").with(user("staff1").roles("STAFF")))
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("value=\"5%_\"").doesNotContain("5\\%");
    }
}
