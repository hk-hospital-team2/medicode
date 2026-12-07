package kr.medicode.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import kr.medicode.audit.AuditService;
import kr.medicode.check.CheckMapper;
import kr.medicode.check.CheckService;
import kr.medicode.external.MfdsRecords.CollectResult;
import kr.medicode.link.LinkAutoService;
import tools.jackson.databind.json.JsonMapper;

/**
 * 식약처 공급중단 수집·대조(MDC-027, T-29·T-30). 실제 호출 없이, 포털 문서의 필드 이름으로 만든 가짜 응답을 돌려주는 곳(MfdsSource)을 쓴다.
 * 발판 데이터(DEMO01~20, 판 기준일 2023-08-31)와 맞춰 본다.
 * <ul>
 *   <li>T1: 표준코드 8809900001011 → DEMO01(990000101)과 걸림</li>
 *   <li>T2: 표준코드 8800000000001 → 걸리는 원내 품목 없음</li>
 *   <li>T3: 취하 / 보고번호 없음 → 건너뜀</li>
 * </ul>
 */
@MedicodeTest
@TestPropertySource(properties = "public-api.service-key=")   // .env 에 진짜 키가 있어도 시험이 식약처를 부르지 않게
@Transactional
class MfdsTests {

    @Autowired
    DataSource dataSource;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LinkAutoService link;

    @Autowired
    CheckService check;

    @Autowired
    MfdsMapper mfdsMapper;

    @Autowired
    CheckMapper checkMapper;

    @Autowired
    AuditService audit;

    @Autowired
    JsonMapper json;

    @Autowired
    MockMvc mvc;

    /** 시험이 정한 응답을 그대로 주는 가짜 식약처 */
    String response;

    MfdsService service;

    @BeforeEach
    void data() {
        DatabasePopulatorUtils.execute(
                new ResourceDatabasePopulator(new ClassPathResource("db/seed/R__local_demo_flow.sql")), dataSource);
        long versionId = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2023-08-31'", Long.class);
        jdbc.update("UPDATE std_code_version SET is_current = (version_id = ?)", versionId);
        link.run(versionId);
        check.run("MANUAL", versionId);
        response = MfdsParserTests.page(4, "[" + MfdsParserTests.item("T1", "8809900001011", "처리완료") + ","
                + MfdsParserTests.item("T2", "8800000000001", "처리완료") + ","
                + MfdsParserTests.item("T3", "8809900001021", "취하") + ","
                + MfdsParserTests.item(null, "8809900001031", "처리완료") + "]");
        service = new MfdsService((pageNo, rows) -> response, mfdsMapper, checkMapper, audit, json);
        as("admin1", "ADMIN");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    static void as(String login, String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    List<Map<String, Object>> ext() {
        return jdbc.queryForList("""
                SELECT c.result_id, h.hosp_code, c.run_state, c.status, c.priority_flag, c.group_key, c.cause_value,
                       c.mfds_notice_id, c.is_demo, c.detail_json
                  FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id
                 WHERE c.rule_id = 'EXT-001' ORDER BY h.hosp_code""");
    }

    @Test
    void 수집하면_저장하고_원내_품목에_걸린_것만_검토_대상이_된다() {
        CollectResult r = service.collect();

        assertThat(r.fetched()).isEqualTo(2);
        assertThat(r.inserted()).isEqualTo(2);
        assertThat(r.skipped()).isEqualTo(2);
        assertThat(r.matched()).isEqualTo(1);
        assertThat(r.newCnt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mfds_notice WHERE source = 'SUPPLY'", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT raw_json FROM mfds_notice WHERE notice_key = 'T1'", String.class))
                .contains("SUSPEND_REPORT_SEQ");

        List<Map<String, Object>> rows = ext();
        assertThat(rows).hasSize(1);
        Map<String, Object> row = rows.get(0);
        assertThat(row.get("hosp_code")).isEqualTo("DEMO01");
        assertThat(row.get("run_state")).isEqualTo("NEW");
        assertThat(row.get("status")).isEqualTo("OPEN");
        assertThat(row.get("priority_flag")).isEqualTo("URGENT");
        assertThat(row.get("group_key")).isEqualTo("T1");
        assertThat(row.get("mfds_notice_id")).isNotNull();
        assertThat(String.valueOf(row.get("is_demo"))).isIn("true", "1");
        assertThat((String) row.get("cause_value")).contains("T1").contains("20261201");
        assertThat(jdbc.queryForObject("SELECT trigger_type FROM check_run ORDER BY run_id DESC LIMIT 1", String.class))
                .isEqualTo("MFDS");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'MFDS_COLLECT'", Integer.class)).isEqualTo(1);
    }

    @Test
    void 같은_보고는_다시_수집해도_한_번만_저장하고_처리_상태가_유지된다() {
        service.collect();
        jdbc.update("UPDATE check_result SET status = 'DONE', note = '시험 처리' WHERE rule_id = 'EXT-001'");

        CollectResult again = service.collect();

        assertThat(again.inserted()).isZero();
        assertThat(again.alreadyIn()).isEqualTo(2);
        assertThat(again.newCnt()).isZero();
        assertThat(again.keepCnt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mfds_notice WHERE source = 'SUPPLY'", Integer.class)).isEqualTo(2);
        List<Map<String, Object>> rows = ext();
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("run_state")).isEqualTo("KEEP");
        assertThat(rows.get(0).get("status")).isEqualTo("DONE");
    }

    @Test
    void 연결이_바뀌어_더_이상_안_걸리면_해소되고_다시_걸리면_재발로_미처리가_된다() {
        service.collect();
        jdbc.update("UPDATE check_result SET status = 'DONE', note = '시험 처리' WHERE rule_id = 'EXT-001'");
        jdbc.update("UPDATE item_link SET is_current = FALSE WHERE item_id = (SELECT item_id FROM hospital_item WHERE hosp_code = 'DEMO01')");
        jdbc.update("UPDATE hospital_item SET ins_code = '990000199' WHERE hosp_code = 'DEMO01'");

        CollectResult gone = service.recheck(0, 0, 0);
        assertThat(gone.resolvedCnt()).isEqualTo(1);
        assertThat(ext().get(0).get("run_state")).isEqualTo("RESOLVED");

        jdbc.update("UPDATE hospital_item SET ins_code = '990000101' WHERE hosp_code = 'DEMO01'");
        CollectResult back = service.recheck(0, 0, 0);
        assertThat(back.reopenCnt()).isEqualTo(1);
        assertThat(ext().get(0).get("run_state")).isEqualTo("REOPEN");
        assertThat(ext().get(0).get("status")).isEqualTo("OPEN");
    }

    @Test
    void 식약처_오류면_아무것도_저장하지_않고_예외() {
        response = "{\"OpenAPI_ServiceResponse\":{\"cmmMsgHeader\":{\"errMsg\":\"SERVICE_KEY_IS_NULL\",\"returnAuthMsg\":\"서비스 접근거부\"}}}";
        assertThatThrownBy(() -> service.collect()).isInstanceOf(MfdsException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mfds_notice WHERE source = 'SUPPLY'", Integer.class)).isZero();
    }

    @Test
    void 시연용_가짜_보고로_지금_대조하면_DEMO01_DEMO02가_걸린다() {
        DatabasePopulatorUtils.execute(
                new ResourceDatabasePopulator(new ClassPathResource("db/seed/R__local_demo_mfds.sql")), dataSource);

        CollectResult r = service.recheck(0, 0, 0);

        assertThat(r.matched()).isEqualTo(2);
        assertThat(ext()).extracting(m -> m.get("hosp_code")).containsExactly("DEMO01", "DEMO02");
    }

    @Test
    void API_수집은_관리자만_인증키가_없으면_503_상태는_누구나() throws Exception {
        mvc.perform(post("/api/mfds/collect").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/mfds/collect").with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("PUBLIC_API_KEY")));
        mvc.perform(get("/api/mfds/status").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyConfigured").value(false))
                .andExpect(jsonPath("$.noticeCount").isNumber());
        mvc.perform(get("/external").param("tab", "mfds").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk());
    }

    @Test
    void 한_칸에_코드가_여러_개이거나_품목기준코드만_있어도_걸린다() {
        // M1: 앞 코드는 안 걸리고 뒤 코드(DEMO02)가 걸림. M2: 13자리 없이 품목기준코드 202390003(DEMO03)만 있음.
        // M3: 어느 원내 품목과도 안 걸림. M4: 13자리 코드가 있으면 9자리 값은 쓰지 않음(202390004 = DEMO04 는 안 걸림)
        response = MfdsParserTests.page(4, "[" + MfdsParserTests.item("M1", "8800000000001\\r\\n8809900001021\\r\\n", "처리완료") + ","
                + MfdsParserTests.item("M2", "202390003", "처리완료") + ","
                + MfdsParserTests.item("M3", "8800000000002\\r\\n199999999", "처리완료") + ","
                + MfdsParserTests.item("M4", "8800000000003 202390004", "처리완료") + "]");

        CollectResult r = service.collect();

        assertThat(r.inserted()).isEqualTo(4);
        assertThat(r.matched()).isEqualTo(2);
        List<Map<String, Object>> rows = ext();
        assertThat(rows).extracting(m -> m.get("hosp_code")).containsExactly("DEMO02", "DEMO03");
        assertThat(rows).extracting(m -> m.get("group_key")).containsExactly("M1", "M2");
        assertThat((String) rows.get(1).get("detail_json")).contains("SEQ");
        assertThat((String) rows.get(0).get("detail_json")).contains("STD");
    }
}
