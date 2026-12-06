package kr.medicode.link;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import kr.medicode.stdcode.CompanyNames;

/**
 * 보험코드 자동 연결(MDC-010, T-13·T-14). 작은 가짜 표준코드 판(2092-01-31)과 원내 품목 8개로 단계마다 하나씩 맞춘다.
 * 실제 1,803개 결과(① 1,557 · ②-1 66 · ②-2 163 · 없음 17)는 시험용 앱에서 실제 파일로 확인한다.
 */
@MedicodeTest
@Transactional
@WithMockUser(username = "staff1", roles = "STAFF")
class LinkTests {

    @Autowired
    LinkAutoService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    long versionId;

    void std(String std, String rep, String product, String company) {
        jdbc.update("""
                INSERT INTO std_code (version_id, std_code, rep_code, product_code, item_seq, product_name, company,
                                      company_norm, raw_line)
                VALUES (?, ?, ?, ?, '199900001', '가짜약', ?, ?, '가짜 줄')""",
                versionId, std, rep, product, company, CompanyNames.normalize(company));
    }

    void item(String hospCode, String insCode, String company) {
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, company, is_demo)
                VALUES (?, (SELECT notice_id FROM bid_notice WHERE notice_no = '99801'), ?, ?, TRUE)""",
                hospCode, insCode, company);
    }

    String method(String hospCode) {
        return jdbc.queryForObject("""
                SELECT l.link_method FROM item_link l JOIN hospital_item h ON h.item_id = l.item_id
                 WHERE h.hosp_code = ? AND l.is_current = TRUE""", String.class, hospCode);
    }

    int links(String hospCode) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM item_link l JOIN hospital_item h ON h.item_id = l.item_id WHERE h.hosp_code = ?""",
                Integer.class, hospCode);
    }

    @BeforeEach
    void data() {
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, row_count) VALUES ('2092-01-31', 'fake.csv', 5)");
        versionId = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2092-01-31'", Long.class);
        std("8806400000019", "8806400000002", "640000001", "가짜제약");           // ① 제품코드 640000001
        std("8806500000037", "8806500000020", "650000003", "가짜제약");           // ②-1 대표코드 가운데 650000002
        std("8806600000048", "8806600000000", "660000009", "가짜제약(주)");       // ②-2 포장 660000004
        std("8806700000052", "8806700000000", "670000009", "다른제약");           // ②-2 포장 670000005
        std("8806800000066", "8806800000000", "680000009", "가짜제약");           // ②-2 포장 680000006

        jdbc.update("""
                INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name)
                VALUES ('99801', '2092-04-21', 'REGULAR', 'REGULAR', 2092, '가짜.xlsx')""");
        item("LTEST01", "640000001", null);              // ①
        item("LTEST02", "650000002", null);              // ②-1
        item("LTEST03", "660000004", "(주)가짜-제약");     // ②-2 업체명 같음(표기·붙임표만 다름)
        item("LTEST04", "670000005", "(주)가짜제약");      // ②-2 업체명 다름 → 확인 필요
        item("LTEST05", "680000006", null);              // ②-2 병원 업체명 없음 → 비교 불가
        item("LTEST06", null, null);                     // 보험코드 '없음' → 연결 없음
        item("LTEST07", "699999999", null);              // 표준코드에 없음 → 연결 없음
        item("LTEST08", "640000001", null);              // 승인으로 바꾼 연결
        jdbc.update("""
                INSERT INTO item_link (item_id, version_id, ins_code, link_method)
                VALUES ((SELECT item_id FROM hospital_item WHERE hosp_code = 'LTEST08'), ?, '650000003', 'MANUAL')""",
                versionId);
    }

    @Test
    void linksStepByStepAndSendsDifferentCompanyToCheck() {
        LinkRunResult r = service.run(versionId);

        assertThat(r.baseDate()).hasToString("2092-01-31");
        assertThat(r.product()).isEqualTo(1);
        assertThat(r.rep()).isEqualTo(1);
        assertThat(r.packOk()).isEqualTo(1);
        assertThat(r.packMismatch()).isEqualTo(1);
        assertThat(r.packUncomparable()).isEqualTo(1);
        assertThat(r.none()).isEqualTo(2);
        assertThat(r.manualKept()).isEqualTo(1);
        assertThat(r.changed()).isEqualTo(7);

        assertThat(method("LTEST01")).isEqualTo("PRODUCT");
        assertThat(method("LTEST02")).isEqualTo("REP");
        assertThat(method("LTEST03")).isEqualTo("PACK_OK");
        assertThat(method("LTEST04")).isEqualTo("PACK_CHECK");
        assertThat(method("LTEST05")).isEqualTo("PACK_CHECK");
        assertThat(method("LTEST06")).isEqualTo("NONE");
        assertThat(method("LTEST07")).isEqualTo("NONE");
        assertThat(method("LTEST08")).isEqualTo("MANUAL");
        Map<String, Object> l1 = jdbc.queryForMap("""
                SELECT l.ins_code, l.rep_code, l.item_seq, l.version_id FROM item_link l
                  JOIN hospital_item h ON h.item_id = l.item_id WHERE h.hosp_code = 'LTEST01' AND l.is_current = TRUE""");
        assertThat(l1).containsEntry("ins_code", "640000001").containsEntry("rep_code", "8806400000002")
                .containsEntry("item_seq", "199900001").containsEntry("version_id", versionId);
        assertThat(jdbc.queryForObject("""
                SELECT l.ins_code FROM item_link l JOIN hospital_item h ON h.item_id = l.item_id
                 WHERE h.hosp_code = 'LTEST07' AND l.is_current = TRUE""", String.class)).isNull();

        assertThat(service.packChecks()).filteredOn(c -> c.hospCode().startsWith("LTEST"))
                .extracting(LinkViews.PackCheckRow::hospCode, LinkViews.PackCheckRow::stdCompanies,
                        LinkViews.PackCheckRow::uncomparable)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("LTEST04", "다른제약", false),
                        org.assertj.core.groups.Tuple.tuple("LTEST05", "가짜제약", true));
        assertThat(service.noneItems()).extracting(LinkViews.NoneRow::hospCode).contains("LTEST06", "LTEST07");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'LINK_AUTO' AND target_id = ?",
                Integer.class, String.valueOf(versionId))).isEqualTo(1);
    }

    @Test
    void runningAgainKeepsRowsAndManualLinksAndKeepsOldLinkWhenResultChanges() {
        service.run(versionId);
        LinkRunResult again = service.run(versionId);
        assertThat(again.changed()).isZero();
        assertThat(again.unchanged()).isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM item_link l JOIN hospital_item h ON h.item_id = l.item_id "
                + "WHERE h.hosp_code LIKE 'LTEST%'", Integer.class)).isEqualTo(8);          // 7 + 승인 1, 늘지 않음
        assertThat(method("LTEST08")).isEqualTo("MANUAL");
        assertThat(links("LTEST08")).isEqualTo(1);

        // 병원 업체명이 바뀌면(다음 공고) 판정이 바뀌고, 지난 연결은 지우지 않고 남는다
        jdbc.update("UPDATE hospital_item SET company = '다른제약 주식회사' WHERE hosp_code = 'LTEST04'");
        LinkRunResult third = service.run(versionId);
        assertThat(third.changed()).isEqualTo(1);
        assertThat(method("LTEST04")).isEqualTo("PACK_OK");
        assertThat(links("LTEST04")).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM item_link l JOIN hospital_item h ON h.item_id = l.item_id
                 WHERE h.hosp_code = 'LTEST04' AND l.is_current = FALSE AND l.retired_at IS NOT NULL
                   AND l.link_method = 'PACK_CHECK'""", Integer.class)).isEqualTo(1);

        assertThatThrownBy(() -> service.run(-1L))
                .isInstanceOf(LinkException.class)
                .satisfies(e -> assertThat(((LinkException) e).status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void screenForEveryoneRunForStaffAndAdmin() throws Exception {
        jdbc.update("UPDATE std_code_version SET is_current = (version_id = ?)", versionId);

        mvc.perform(post("/api/link/auto").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseDate").value("2092-01-31"))
                .andExpect(jsonPath("$.packMismatch").value(1));
        mvc.perform(post("/api/link/auto").with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/links/auto").with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());

        mvc.perform(get("/links").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("LTEST04")))
                .andExpect(content().string(containsString("업체명 다름")))
                .andExpect(content().string(containsString("②-2 확인 필요")));
        mvc.perform(get("/api/links").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentBaseDate").value("2092-01-31"));
        mvc.perform(post("/links/auto").with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
    }
}
