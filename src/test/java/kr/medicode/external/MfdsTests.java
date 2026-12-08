package kr.medicode.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import kr.medicode.check.CheckService;
import kr.medicode.external.MfdsViews.CollectResult;
import kr.medicode.external.MfdsViews.MatchResult;
import kr.medicode.link.LinkAutoService;

/**
 * 식약처 공급중단·회수 수집(MDC-027, T-29·T-30). 실제 API 대신 같은 모양의 가짜 행을 넘기고, 발판 데이터(DEMO01~20)와 맞춘다.
 * <ul>
 *   <li>공급중단: DEMO01 품목기준코드 · DEMO02 표준코드(옛 보고, 참고) · DEMO03 제품명·업체명 · DEMO05 품목기준코드(이름 달라도)</li>
 *   <li>회수: DEMO04 표준코드(품목기준코드는 DEMO05 것이지만 표준코드가 먼저) · DEMO06 품목기준코드(표준코드 빈칸)</li>
 *   <li>같은 보고 번호·같은 회수 행은 한 번만 저장, 다시 받아도 늘지 않고 결과는 유지</li>
 * </ul>
 */
@MedicodeTest
@Transactional
class MfdsTests {

    static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;

    @Autowired
    DataSource dataSource;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LinkAutoService link;

    @Autowired
    CheckService check;

    @Autowired
    MfdsService service;

    @Autowired
    MockMvc mvc;

    @BeforeEach
    void data() {
        DatabasePopulatorUtils.execute(
                new ResourceDatabasePopulator(new ClassPathResource("db/seed/R__local_demo_flow.sql")), dataSource);
        long versionId = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2023-08-31'", Long.class);
        jdbc.update("UPDATE std_code_version SET is_current = (version_id = ?)", versionId);
        link.run(versionId);
        check.run("MANUAL", versionId);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("admin1", null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    static String daysAgo(int n) {
        return LocalDate.now().minusDays(n).format(YMD);
    }

    static List<Map<String, Object>> supply() {
        List<Map<String, Object>> l = new ArrayList<>();
        l.add(row("SUSPEND_REPORT_SEQ", "2091000001", "ITEM_SEQ", "202390001", "ITEM_NAME", "다른이름정", "ENTP_NAME", "다른제약",
                "EDI_CODE", null, "REPORT_DATE", daysAgo(10), "SUSPEND_REASON", "원료 수급 문제"));
        l.add(row("SUSPEND_REPORT_SEQ", "2091000002", "ITEM_SEQ", "999999999", "ITEM_NAME", "시연정B", "ENTP_NAME", "시연제약",
                "EDI_CODE", "8809900001021, 990000999 \r\n", "REPORT_DATE", "20150701", "SUSPEND_REASON", "수요 감소"));
        l.add(row("SUSPEND_REPORT_SEQ", "2091000003", "ITEM_SEQ", null, "ITEM_NAME", "시연캡슐C 5밀리그램", "ENTP_NAME", "(주)시연제약",
                "EDI_CODE", "", "REPORT_DATE", daysAgo(400), "SUSPEND_REASON", "생산 중단"));
        l.add(row("SUSPEND_REPORT_SEQ", "2091000001", "ITEM_SEQ", "202390001", "ITEM_NAME", "다른이름정", "ENTP_NAME", "다른제약",
                "EDI_CODE", null, "REPORT_DATE", daysAgo(10), "SUSPEND_REASON", "같은 보고가 두 번 옴"));
        l.add(row("SUSPEND_REPORT_SEQ", "2091000005", "ITEM_SEQ", "202390005", "ITEM_NAME", "전혀다른정", "ENTP_NAME", "가상바이오",
                "EDI_CODE", null, "REPORT_DATE", daysAgo(30), "SUSPEND_REASON", "수입 중단"));
        l.add(row("SUSPEND_REPORT_SEQ", "2091000006", "ITEM_SEQ", "111111111", "ITEM_NAME", "없는정", "ENTP_NAME", "없는제약",
                "EDI_CODE", "8800000000001", "REPORT_DATE", daysAgo(1), "SUSPEND_REASON", "원내에 없음"));
        l.add(row("SUSPEND_REPORT_SEQ", null, "ITEM_SEQ", "202390007", "ITEM_NAME", "고유 값 없는 행"));
        return l;
    }

    static List<Map<String, Object>> recall() {
        Map<String, Object> r1 = row("PRDUCT", "시연주D 1그램", "ENTRPS", "시연제약", "RTRVL_RESN", "불순물 허용기준 초과",
                "STD_CD", "8809900001041", "ITEM_SEQ", "202390005", "RECALL_COMMAND_DATE", daysAgo(0));
        List<Map<String, Object>> l = new ArrayList<>();
        l.add(r1);
        l.add(row("PRDUCT", "시연시럽F 100밀리리터", "ENTRPS", "시연제약", "RTRVL_RESN", "미생물 한도 부적합", "STD_CD", "",
                "ITEM_SEQ", "202390006", "RECALL_COMMAND_DATE", "20240105"));
        l.add(new LinkedHashMap<>(r1));
        return l;
    }

    static MfdsSource fake(List<Map<String, Object>> supply, List<Map<String, Object>> recall) {
        return source -> MfdsNotice.SUPPLY.equals(source) ? supply : recall;
    }

    Map<String, Object> result(String rule, String hosp) {
        return jdbc.queryForMap("SELECT c.* FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id"
                + " WHERE c.rule_id = ? AND h.hosp_code = ?", rule, hosp);
    }

    List<String> hits(String rule) {
        return jdbc.queryForList("SELECT h.hosp_code FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id"
                + " WHERE c.rule_id = ? AND c.run_state <> 'RESOLVED' ORDER BY h.hosp_code", String.class, rule);
    }

    @Test
    void collectStoresOnceAndMatchesInOrder() {
        CollectResult r = service.collect("MANUAL", "admin1", fake(supply(), recall()));

        assertThat(r.supplyTotal()).isEqualTo(7);
        assertThat(r.recallTotal()).isEqualTo(3);
        assertThat(r.inserted()).isEqualTo(7);            // 공급중단 5(중복 1·고유 값 없음 1 뺌) + 회수 2(같은 행 1 뺌)
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mfds_notice", Integer.class)).isEqualTo(7);
        assertThat(hits("EXT-001")).containsExactly("DEMO01", "DEMO02", "DEMO03", "DEMO05");
        assertThat(hits("EXT-002")).containsExactly("DEMO04", "DEMO06");
        assertThat(r.matchedItems()).isEqualTo(6);
        assertThat(r.newCnt()).isEqualTo(6);

        // 근거: 품목기준코드 / 표준코드 / 제품명·업체명. 회수는 표준코드가 품목기준코드보다 먼저
        assertThat((String) result("EXT-001", "DEMO01").get("detail_json")).contains("\"basis\":\"SEQ\"").contains("원료 수급 문제");
        assertThat((String) result("EXT-001", "DEMO02").get("detail_json")).contains("\"basis\":\"CODE\"");
        assertThat((String) result("EXT-001", "DEMO03").get("detail_json")).contains("\"basis\":\"NAME\"");
        assertThat((String) result("EXT-002", "DEMO04").get("detail_json")).contains("\"basis\":\"CODE\"");
        assertThat((String) result("EXT-002", "DEMO06").get("detail_json")).contains("\"basis\":\"SEQ\"");
        assertThat(hits("EXT-002")).doesNotContain("DEMO05");

        // 1년 안 공지면 우선 검토, 오래된 공지는 참고. 근거 공지를 결과에 남김
        assertThat(result("EXT-001", "DEMO01").get("priority_flag")).isEqualTo("URGENT");
        assertThat(result("EXT-001", "DEMO02").get("priority_flag")).isEqualTo("INFO");
        assertThat(result("EXT-001", "DEMO03").get("priority_flag")).isEqualTo("INFO");
        assertThat(result("EXT-002", "DEMO06").get("priority_flag")).isEqualTo("INFO");
        Long noticeId = jdbc.queryForObject("SELECT notice_id FROM mfds_notice WHERE source = 'SUPPLY' AND notice_key = '2091000001'", Long.class);
        assertThat(result("EXT-001", "DEMO01").get("mfds_notice_id")).isEqualTo(noticeId);
        assertThat(jdbc.queryForObject("SELECT std_code FROM mfds_notice WHERE notice_key = '2091000002'", String.class))
                .isEqualTo("8809900001021");
        assertThat(jdbc.queryForObject("SELECT trigger_type FROM check_run WHERE run_id = ?", String.class, r.runId()))
                .isEqualTo("MFDS");

        // 수집 기록·감사 이력
        Map<String, Object> f = jdbc.queryForMap("SELECT * FROM mfds_fetch WHERE fetch_id = ?", r.fetchId());
        assertThat(f.get("success")).isEqualTo(true);
        assertThat(f.get("matched_items")).isEqualTo(6);
        assertThat(f.get("requested_by")).isEqualTo("admin1");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'MFDS_COLLECT' AND target_id = ?",
                Integer.class, String.valueOf(r.fetchId()))).isEqualTo(1);
    }

    @Test
    void collectAgainKeepsAndNewNoticeReopens() {
        service.collect("MANUAL", "admin1", fake(supply(), recall()));
        long resultId = ((Number) result("EXT-001", "DEMO01").get("result_id")).longValue();
        jdbc.update("UPDATE check_result SET status = 'DONE', note = '대체약 확보' WHERE result_id = ?", resultId);

        CollectResult again = service.collect("SCHEDULE", null, fake(supply(), recall()));
        assertThat(again.inserted()).isZero();
        assertThat(again.keepCnt()).isEqualTo(6);
        assertThat(again.newCnt() + again.reopenCnt() + again.resolvedCnt()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mfds_notice", Integer.class)).isEqualTo(7);
        assertThat(result("EXT-001", "DEMO01").get("status")).isEqualTo("DONE");

        // DEMO01 에 새 공급중단 보고 → 재발, 다시 미처리
        List<Map<String, Object>> more = supply();
        more.add(row("SUSPEND_REPORT_SEQ", "2091000009", "ITEM_SEQ", "202390001", "ITEM_NAME", "다른이름정", "ENTP_NAME", "다른제약",
                "REPORT_DATE", daysAgo(0), "SUSPEND_REASON", "재고 소진"));
        CollectResult third = service.collect("MANUAL", "admin1", fake(more, recall()));
        assertThat(third.inserted()).isEqualTo(1);
        assertThat(third.reopenCnt()).isEqualTo(1);
        Map<String, Object> d1 = result("EXT-001", "DEMO01");
        assertThat(d1.get("run_state")).isEqualTo("REOPEN");
        assertThat(d1.get("status")).isEqualTo("OPEN");
        assertThat((String) d1.get("detail_json")).contains("재고 소진").contains("\"count\":2");
    }

    @Test
    void checkEngineLeavesExternalResultsAndRematchResolves() {
        service.collect("MANUAL", "admin1", fake(supply(), recall()));
        check.run("MANUAL", null);
        assertThat(hits("EXT-001")).hasSize(4);
        assertThat(hits("EXT-002")).hasSize(2);

        // DEMO06 이 다른 코드로 연결되면 저장된 공지로 다시 대조할 때 해소
        jdbc.update("UPDATE item_link l JOIN hospital_item h ON h.item_id = l.item_id SET l.ins_code = '990000999',"
                + " l.item_seq = NULL WHERE h.hosp_code = 'DEMO06' AND l.is_current = TRUE");
        MatchResult m = service.rematch();
        assertThat(m.notices()).isEqualTo(7);
        assertThat(m.resolvedCnt()).isEqualTo(1);
        assertThat(result("EXT-002", "DEMO06").get("run_state")).isEqualTo("RESOLVED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'MFDS_MATCH'", Integer.class)).isEqualTo(1);
    }

    @Test
    void failureKeepsLastSuccessAndPreviousResults() {
        CollectResult ok = service.collect("MANUAL", "admin1", fake(supply(), recall()));

        assertThatThrownBy(() -> service.collect("SCHEDULE", null, source -> {
            throw new MfdsException("공급중단 API가 HTTP 500 로 응답했습니다(1쪽).");
        })).isInstanceOf(MfdsException.class);

        MfdsViews.Status s = service.status();
        assertThat(s.lastSuccess().fetchId()).isEqualTo(ok.fetchId());
        assertThat(s.lastFailed()).isTrue();
        assertThat(s.lastFetch().message()).contains("HTTP 500");
        assertThat(s.supplyCount()).isEqualTo(5);
        assertThat(s.recallCount()).isEqualTo(2);
        assertThat(s.supplyItems()).isEqualTo(4);
        assertThat(s.recallItems()).isEqualTo(2);
        assertThat(hits("EXT-001")).hasSize(4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'MFDS_COLLECT_FAIL'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void secondFetchIsComparedWithPreviousSuccess() throws Exception {
        CollectResult first = service.collect("MANUAL", "admin1", fake(supply(), recall()));
        assertThat(service.newNotices(first.fetchId(), 20)).hasSize(7);

        // 다음 날: 공급중단 보고 하나가 늘었고, 그 보고가 DEMO04(표준코드 8809900001041)에 걸린다
        List<Map<String, Object>> more = supply();
        more.add(row("SUSPEND_REPORT_SEQ", "2091000010", "ITEM_SEQ", "111111112", "ITEM_NAME", "새보고정", "ENTP_NAME", "새제약",
                "EDI_CODE", "8809900001041", "REPORT_DATE", daysAgo(0), "SUSPEND_REASON", "제조소 변경"));
        CollectResult second = service.collect("SCHEDULE", null, fake(more, recall()));
        assertThat(second.inserted()).isEqualTo(1);

        List<MfdsViews.FetchStep> steps = service.recentSteps();
        MfdsViews.FetchStep s = steps.get(0);
        assertThat(s.fetch().fetchId()).isEqualTo(second.fetchId());
        assertThat(s.previous().fetchId()).isEqualTo(first.fetchId());
        assertThat(s.supplyDelta()).isEqualTo(1);
        assertThat(s.recallDelta()).isZero();
        assertThat(s.supplySigned()).isEqualTo("+1");
        assertThat(s.newItems()).isEqualTo(1);
        assertThat(s.resolvedItems()).isZero();
        assertThat(steps.get(1).previous()).isNull();       // 첫 수집은 비교할 앞 수집이 없다
        assertThat(steps.get(1).supplyDelta()).isNull();

        assertThat(service.newNotices(second.fetchId(), 20)).singleElement().satisfies(n -> {
            assertThat(n.productName()).isEqualTo("새보고정");
            assertThat(n.hospCodes()).isEqualTo("DEMO04");
        });

        mvc.perform(get("/external").param("tab", "mfds").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("직전 수집과 비교")))
                .andExpect(content().string(containsString("새보고정")))
                .andExpect(content().string(containsString("제조소 변경")))
                .andExpect(content().string(containsString("+1 · 0")));
    }

    @Test
    void screenAndApi() throws Exception {
        service.collect("MANUAL", "admin1", fake(supply(), recall()));

        mvc.perform(get("/external").param("tab", "mfds").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("DEMO01")))
                .andExpect(content().string(containsString("원료 수급 문제")))
                .andExpect(content().string(containsString("다시 대조")))
                .andExpect(content().string(not(containsString("지금 수집</button>"))));
        mvc.perform(get("/external").param("tab", "mfds").param("state", "EXT-002").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("DEMO04")))
                .andExpect(content().string(not(containsString("DEMO01"))));
        mvc.perform(get("/checks").param("rule", "EXT-001").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("품목기준코드로 맞음")));

        // 지금 수집은 관리자만. 시험에는 인증 키가 없어 꺼져 있다고 알린다
        mvc.perform(post("/external/mfds/collect").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/mfds/collect").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/external/mfds/collect").with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", containsString("인증 키")));
        mvc.perform(post("/api/mfds/collect").with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.lastSuccessAt").exists());
        mvc.perform(post("/external/mfds/match").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("matched"));

        mvc.perform(get("/api/mfds/status").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.supplyCount").value(5))
                .andExpect(jsonPath("$.supplyItems").value(4))
                .andExpect(jsonPath("$.recallItems").value(2));
    }
}
