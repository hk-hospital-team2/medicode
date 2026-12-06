package kr.medicode.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import kr.medicode.check.CheckService;
import kr.medicode.item.ItemViews.ItemDetail;
import kr.medicode.item.ItemViews.ItemPage;
import kr.medicode.item.ItemViews.ItemRow;
import kr.medicode.link.LinkAutoService;

/**
 * 품목 마스터 목록·상세(MDC-008, T-12). 발판 데이터(DEMO01~20, 연결 방식·점검 규칙이 하나씩 다 있음)를 쓰고,
 * DEMO13(현재 판에 없는 코드)은 승인으로 990000108에 연결을 바꾼 것처럼 만든다(이전 연결 보존 확인).
 */
@MedicodeTest
@Transactional
class ItemTests {

    @Autowired
    DataSource dataSource;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LinkAutoService link;

    @Autowired
    CheckService check;

    @Autowired
    ItemService service;

    @Autowired
    MockMvc mvc;

    long item13;

    @BeforeEach
    void data() {
        DatabasePopulatorUtils.execute(
                new ResourceDatabasePopulator(new ClassPathResource("db/seed/R__local_demo_flow.sql")), dataSource);
        long v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2023-08-31'", Long.class);
        jdbc.update("UPDATE std_code_version SET is_current = (version_id = ?)", v);
        jdbc.update("UPDATE hospital_item SET is_exit_prevent = TRUE WHERE hosp_code = 'DEMO07'");
        link.run(v);
        check.run("MANUAL", v);

        item13 = id("DEMO13");
        jdbc.update("""
                INSERT INTO link_proposal (item_id, old_ins_code, new_ins_code, reason, status, proposed_by, decided_by, decided_at)
                VALUES (?, '990000413', '990000108', '시험: 같은 제품의 다른 코드', 'APPROVED',
                        (SELECT user_id FROM app_user WHERE login_id = 'staff1'),
                        (SELECT user_id FROM app_user WHERE login_id = 'approver1'), NOW())""", item13);
        long proposal = jdbc.queryForObject("SELECT MAX(proposal_id) FROM link_proposal WHERE item_id = ?", Long.class, item13);
        jdbc.update("UPDATE item_link SET is_current = FALSE, retired_at = NOW() WHERE item_id = ? AND is_current = TRUE",
                item13);
        jdbc.update("""
                INSERT INTO item_link (item_id, version_id, ins_code, rep_code, item_seq, link_method, proposal_id)
                VALUES (?, ?, '990000108', NULL, '202390008', 'MANUAL', ?)""", item13, v, proposal);
    }

    long id(String hospCode) {
        return jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = ?", Long.class, hospCode);
    }

    List<String> codes(String q, String check, String method, String group, Boolean exit) {
        return service.list(ItemService.filter(q, check, method, group, exit), 1).rows().stream()
                .map(ItemRow::hospCode).toList();
    }

    @Test
    void searchesAndFiltersByCheckLinkMethodGroupAndExitPrevent() {
        ItemPage all = service.list(ItemService.filter("DEMO", null, null, null, null), 1);
        assertThat(all.total()).isEqualTo(20);
        assertThat(all.baseDate()).hasToString("2023-08-31");
        assertThat(all.rows()).extracting(ItemRow::hospCode).startsWith("DEMO01", "DEMO02").endsWith("DEMO20");
        assertThat(all.bidGroups()).contains("시연그룹1", "시연그룹4");

        // 제품명은 지금 연결된 코드로 찾는다: DEMO13 은 승인으로 990000108(시연정H)이 됐다
        assertThat(codes("시연정H", null, null, null, null)).containsExactly("DEMO08", "DEMO13");
        assertThat(codes("  9900-00108 ", null, null, null, null)).containsExactly("DEMO08", "DEMO13");
        assertThat(codes("시연성분P", null, null, null, null)).containsExactly("DEMO16");
        assertThat(codes("%", null, null, null, null)).isEmpty();

        assertThat(codes("DEMO", "CHK-004", null, null, null)).containsExactly("DEMO16", "DEMO17", "DEMO18");
        assertThat(codes("DEMO", "ANY", null, null, null)).hasSize(9);
        assertThat(codes("DEMO", "NONE", null, null, null)).hasSize(11).doesNotContain("DEMO12", "DEMO19");
        assertThat(codes("DEMO", null, "PRODUCT", null, null)).hasSize(15);
        assertThat(codes("DEMO", null, "MANUAL", null, null)).containsExactly("DEMO13");
        assertThat(codes("DEMO", null, "NONE", null, null)).containsExactly("DEMO12");
        assertThat(codes("DEMO", null, "UNLINKED", null, null)).isEmpty();
        assertThat(codes("DEMO", null, null, "시연그룹2", null)).containsExactly("DEMO04", "DEMO18");
        assertThat(codes("DEMO", null, null, null, true)).containsExactly("DEMO07");
        assertThat(codes("DEMO", "CHK-005", "PRODUCT", "시연그룹1", false)).containsExactly("DEMO19", "DEMO20");

        // 모르는 거르기 값은 무시한다
        assertThat(ItemService.filter(" ", "XYZ", "BAD", " ", null).any()).isFalse();

        ItemRow r13 = all.rows().stream().filter(r -> r.hospCode().equals("DEMO13")).findFirst().orElseThrow();
        assertThat(r13.insCode()).isEqualTo("990000108");
        assertThat(r13.hospInsCode()).isEqualTo("990000413");
        assertThat(r13.linkLabel()).isEqualTo("승인으로 바꿈");
        assertThat(r13.productName()).isEqualTo("시연정H 2밀리그램");
        assertThat(r13.checkList()).containsExactly("CHK-002");
        assertThat(r13.demo()).isTrue();
        ItemRow r16 = all.rows().stream().filter(r -> r.hospCode().equals("DEMO16")).findFirst().orElseThrow();
        assertThat(r16.urgent()).isTrue();
        ItemRow r18 = all.rows().stream().filter(r -> r.hospCode().equals("DEMO18")).findFirst().orElseThrow();
        assertThat(r18.urgent()).isFalse();
        assertThat(r18.checkList()).containsExactly("CHK-004");

        assertThat(ItemService.filter("DEMO", null, null, "시연그룹2", true).url(2, 5L, "link"))
                .startsWith("/items?q=DEMO&bidGroup=%EC%8B%9C").endsWith("&exitPrevent=true&page=2&id=5&tab=link");
        assertThat(ItemService.filter(null, null, null, null, null).url(1, null, "basic")).isEqualTo("/items");
    }

    @Test
    void detailShowsHospitalAndHiraSideBySideWithCurrentAndRetiredLink() {
        ItemDetail d = service.detail(item13).orElseThrow();
        assertThat(d.item().hospCode()).isEqualTo("DEMO13");
        assertThat(d.item().insCode()).isEqualTo("990000108");
        assertThat(d.item().insCodeRaw()).isEqualTo("990000413");
        assertThat(d.item().firstNoticeNo()).isEqualTo("DEMO2023");
        assertThat(d.std()).singleElement().satisfies(s -> {
            assertThat(s.via()).isEqualTo("P");
            assertThat(s.stdCode()).isEqualTo("8809900001081");
            assertThat(s.company()).isEqualTo("시연제약");
        });
        assertThat(d.currentLink().linkMethod()).isEqualTo("MANUAL");
        assertThat(d.currentLink().proposalId()).isNotNull();
        assertThat(d.pastLinks()).singleElement().satisfies(p -> {
            assertThat(p.linkMethod()).isEqualTo("NONE");
            assertThat(p.retiredAt()).isNotNull();
        });
        assertThat(d.proposals()).singleElement().satisfies(p -> {
            assertThat(p.statusLabel()).isEqualTo("승인");
            assertThat(p.proposedBy()).isEqualTo("담당자1");
            assertThat(p.decidedBy()).isEqualTo("승인자1");
        });
        assertThat(d.checks()).extracting(ItemViews.CheckInfo::ruleId).containsExactly("CHK-002");
        assertThat(d.notices()).extracting(ItemViews.NoticeInfo::noticeNo).containsExactly("DEMO2023");

        // 점검 엔진·자동 연결과 같은 순서로 심평원 행을 고른다: ②-1 대표코드, ②-2 포장코드, '없음'은 맞출 수 없음
        assertThat(service.detail(id("DEMO09")).orElseThrow().std()).extracting(ItemViews.StdInfo::via).containsExactly("R");
        assertThat(service.detail(id("DEMO10")).orElseThrow().std()).extracting(ItemViews.StdInfo::via).containsExactly("S");
        ItemDetail d12 = service.detail(id("DEMO12")).orElseThrow();
        assertThat(d12.std()).isEmpty();
        assertThat(d12.item().insCodeRaw()).isEqualTo("없음");
        assertThat(service.detail(-1L)).isEmpty();
    }

    @Test
    void screenAndApiForEveryRole() throws Exception {
        for (String role : List.of("STAFF", "APPROVER", "ADMIN")) {
            mvc.perform(get("/items").param("q", "DEMO").with(user("u").roles(role)))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("DEMO20")))
                    .andExpect(content().string(containsString("시연용 데이터")));
        }
        String base = "/items?q=DEMO&id=" + item13;
        mvc.perform(get(base).with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("병원 입찰 정보")))
                .andExpect(content().string(containsString("8809900001081")))
                .andExpect(content().string(containsString("시연정H 2밀리그램")));
        mvc.perform(get(base + "&tab=link").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("승인으로 바꿈")))
                .andExpect(content().string(containsString("③ 연결 없음")));
        mvc.perform(get(base + "&tab=check").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("공식 목록 미등록")));
        mvc.perform(get(base + "&tab=history").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("DEMO2023")))
                .andExpect(content().string(containsString("시험: 같은 제품의 다른 코드")));

        mvc.perform(get("/api/items").param("q", "DEMO").param("check", "CHK-004").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.rows[0].hospCode").value("DEMO16"))
                .andExpect(jsonPath("$.rows[0].urgent").value(true));
        mvc.perform(get("/api/items/" + item13).with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentLink.linkMethod").value("MANUAL"))
                .andExpect(jsonPath("$.pastLinks[0].linkMethod").value("NONE"))
                .andExpect(jsonPath("$.std[0].stdCode").value("8809900001081"));
        mvc.perform(get("/api/items/-1").with(user("staff1").roles("STAFF")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/items")).andExpect(status().is3xxRedirection());

        // 점검 결과 화면의 원내코드에서 품목 상세(점검 탭)로 간다
        mvc.perform(get("/checks").param("rule", "CHK-004").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("/items?q=DEMO16&amp;id=" + id("DEMO16") + "&amp;tab=check")));
    }
}
