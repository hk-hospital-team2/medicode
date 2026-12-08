package kr.medicode.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import kr.medicode.link.LinkAutoService;

/**
 * 화면 공통 틀(MDC-030, T-32)과 표기(MDC-028, T-31). 모든 화면이 같은 위 띠(표준코드 기준일·사용자), 아래 상태줄(가상 병원 표기·기준판),
 * 왼쪽 메뉴, 아래 띠를 쓰고, 탭·거르기·상태 색을 화면마다 따로 정의하지 않는다. 시연용 품목에는 "시연용 데이터"가 붙는다.
 */
@MedicodeTest
@Transactional
class ScreenFrameTests {

    static final List<String> SCREENS = List.of("/", "/items", "/checks", "/checks/accuracy", "/approvals", "/bids",
            "/bids/years", "/external", "/links", "/std/search", "/std/versions", "/history", "/settings");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DataSource dataSource;

    @Autowired
    LinkAutoService link;

    String page(String url) throws Exception {
        return mvc.perform(get(url).with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void everyScreenUsesSameFrame() throws Exception {
        for (String url : SCREENS) {
            String html = page(url);
            assertThat(html).as(url)
                    .contains("일산병원 공개 자료를 모델로 한 가상 병원")     // 아래 상태줄(MDC-028)
                    .contains("class=\"base-date\"")                         // 위 띠의 표준코드 기준일(FN-30)
                    .contains("aria-label=\"주 메뉴\"")
                    .contains("/css/app.css")
                    .doesNotContain(".tabs {").doesNotContain(".filters {")  // 탭·거르기는 app.css 하나로
                    .doesNotContain(".tag.");                                // 상태 색도 app.css 하나로
        }
    }

    @Test
    void demoItemsAreMarkedOnLinkScreen() throws Exception {
        DatabasePopulatorUtils.execute(
                new ResourceDatabasePopulator(new ClassPathResource("db/seed/R__local_demo_flow.sql")), dataSource);
        long v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2023-08-31'", Long.class);
        jdbc.update("UPDATE std_code_version SET is_current = (version_id = ?)", v);
        link.run(v);

        String html = page("/links");
        assertThat(html).contains("DEMO", "시연용 데이터");
        assertThat(page("/bids?year=2023")).contains("DEMO2023", "시연용 데이터");
        assertThat(page("/history")).contains("표준코드 2023-08-31 판");    // 위 띠는 지금 판을 따라감
    }
}
