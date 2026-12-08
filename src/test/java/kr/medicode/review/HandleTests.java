package kr.medicode.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import kr.medicode.check.CheckService;
import kr.medicode.check.CheckViews.RuleTab;
import kr.medicode.link.LinkAutoService;
import kr.medicode.review.HandleViews.HandleResult;

/**
 * 점검 결과 처리·일괄 처리(MDC-020, CHECK-005·006, T-22·23). 발판 데이터(DEMO01~20)로 점검을 한 번 돌린 뒤
 * 처리 → 재점검에서 처리 상태가 유지되고, 원인 값이 바뀌면 재발로 미처리가 되는지 본다.
 * 발판: CHK-001 DEMO… 1 · CHK-003 DEMO14(우선 검토)·DEMO15 · CHK-004 DEMO16~18 · CHK-005 DEMO19·DEMO20 한 그룹.
 */
@MedicodeTest
@Transactional
@WithMockUser(username = "staff1", roles = "STAFF")
class HandleTests {

    @Autowired
    DataSource dataSource;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LinkAutoService link;

    @Autowired
    CheckService check;

    @Autowired
    HandleService service;

    @Autowired
    MockMvc mvc;

    long versionId;

    @BeforeEach
    void data() {
        DatabasePopulatorUtils.execute(
                new ResourceDatabasePopulator(new ClassPathResource("db/seed/R__local_demo_flow.sql")), dataSource);
        versionId = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2023-08-31'", Long.class);
        jdbc.update("UPDATE std_code_version SET is_current = (version_id = ?)", versionId);
        link.run(versionId);
        check.run("MANUAL", versionId);
    }

    long result(String rule, String hospCode) {
        return jdbc.queryForObject("""
                SELECT c.result_id FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id
                 WHERE c.rule_id = ? AND h.hosp_code = ?""", Long.class, rule, hospCode);
    }

    Map<String, Object> row(long resultId) {
        return jdbc.queryForMap("""
                SELECT c.status, c.run_state, c.note, u.login_id AS handled_by, c.handled_at
                  FROM check_result c LEFT JOIN app_user u ON u.user_id = c.handled_by WHERE c.result_id = ?""", resultId);
    }

    int audits(String targetId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'CHECK_HANDLE' AND target_id = ?",
                Integer.class, targetId);
    }

    HttpStatus failure(Runnable r) {
        try {
            r.run();
        } catch (HandleException e) {
            return e.status();
        }
        return HttpStatus.OK;
    }

    /**
     * 품목별 이력(MDC-022 ③): 처리하면 품목 상세 이력 탭·API에 그 품목의 처리 기록이 보인다(접속 IP는 안 내보냄).
     * CHK-001 '코드 대상 아님'(MDC-013 ③): 보험코드가 없는 품목만 한꺼번에 고르는 버튼이 있다.
     */
    @Test
    void itemHistoryShowsHandlingAndChk001OffersNoCodePick() throws Exception {
        long r = jdbc.queryForObject("SELECT result_id FROM check_result WHERE rule_id = 'CHK-001' AND run_state <> 'RESOLVED' LIMIT 1", Long.class);
        long itemId = jdbc.queryForObject("SELECT item_id FROM check_result WHERE result_id = ?", Long.class, r);
        jdbc.update("UPDATE check_result SET cause_value = '없음' WHERE result_id = ?", r);

        mvc.perform(get("/checks").param("rule", "CHK-001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"pick-no-code\"")))
                .andExpect(content().string(containsString("data-no-code=\"true\"")));
        mvc.perform(get("/checks").param("rule", "CHK-003"))
                .andExpect(content().string(not(containsString("id=\"pick-no-code\""))));

        // 화면에서 누르는 것과 같은 요청으로 처리(처리자가 감사 기록에 남음)
        mvc.perform(post("/checks/handle").param("ids", String.valueOf(r)).param("status", "EXCEPT")
                        .param("note", "코드 대상 아님: 조제용 원료").param("rule", "CHK-001")
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(redirectedUrl("/checks?rule=CHK-001"));
        mvc.perform(get("/items").param("id", String.valueOf(itemId)).param("tab", "history"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("처리 기록")))
                .andExpect(content().string(containsString("점검 결과 처리")))
                .andExpect(content().string(containsString("코드 대상 아님: 조제용 원료")));
        mvc.perform(get("/api/items/{id}", itemId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.audits[0].action").value("CHECK_HANDLE"))
                .andExpect(jsonPath("$.audits[0].actorLogin").value("staff1"))
                .andExpect(jsonPath("$.audits[0].clientIp").doesNotExist());

        // 무언가 적혀 있는 값(코드 오류일 수 있음)은 '코드 없음'이 아니다
        assertThat(new kr.medicode.check.CheckViews.ResultRow(1L, "CHK-001", 1L, "", "A03900711", null, null, "NEW", "OPEN",
                "X", null, null, null, null, false, null, null, null, null).noCode()).isFalse();
    }

    @Test
    void handleKeepsThroughRecheckAndReopensWhenCauseChanges() {
        long urgent = result("CHK-003", "DEMO14");
        long after = result("CHK-003", "DEMO15");

        assertThat(failure(() -> service.handle(urgent, "DONE", "  "))).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure(() -> service.handle(urgent, "DONE", null))).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure(() -> service.handle(urgent, "OPEN", "근거"))).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure(() -> service.handle(urgent, "DONE", "가".repeat(501)))).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure(() -> service.handle(-1L, "DONE", "근거"))).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(row(urgent).get("status")).isEqualTo("OPEN");

        HandleResult r = service.handle(urgent, "DONE", "  후속 제품으로 연결 변경 제안함 ");
        assertThat(r.handled()).isEqualTo(1);
        assertThat(r.handledIds()).containsExactly(urgent);
        assertThat(row(urgent)).containsEntry("status", "DONE").containsEntry("note", "후속 제품으로 연결 변경 제안함")
                .containsEntry("handled_by", "staff1");
        assertThat(row(urgent).get("handled_at")).isNotNull();
        assertThat(audits(String.valueOf(urgent))).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT detail FROM audit_log WHERE action = 'CHECK_HANDLE' AND target_id = ?",
                String.class, String.valueOf(urgent))).contains("CHK-003 DEMO14", "조치 완료", "후속 제품으로 연결 변경 제안함");
        service.handle(after, "EXCEPT", "병원 확인: 재고 소진까지 사용");

        // 이미 처리한 대상은 409, 감사 기록도 더 생기지 않음
        assertThat(failure(() -> service.handle(urgent, "EXCEPT", "다시"))).isEqualTo(HttpStatus.CONFLICT);
        assertThat(audits(String.valueOf(urgent))).isEqualTo(1);

        // 재점검: 원인 값이 같으면 유지(KEEP)이고 처리 상태도 그대로
        check.run("MANUAL", versionId);
        assertThat(row(urgent)).containsEntry("run_state", "KEEP").containsEntry("status", "DONE");
        assertThat(row(after)).containsEntry("run_state", "KEEP").containsEntry("status", "EXCEPT");

        // 원인 값이 바뀐 것처럼 만들면 재발(REOPEN)로 미처리가 되고, 이전 근거는 남아 화면에 '이전 근거'로 보인다
        jdbc.update("UPDATE check_result SET cause_value = CONCAT(cause_value, '-이전') WHERE result_id = ?", urgent);
        check.run("MANUAL", versionId);
        assertThat(row(urgent)).containsEntry("run_state", "REOPEN").containsEntry("status", "OPEN")
                .containsEntry("note", "후속 제품으로 연결 변경 제안함");
        assertThat(row(after)).containsEntry("status", "EXCEPT");
        // 재발한 대상은 다시 처리할 수 있다
        assertThat(service.handle(urgent, "DONE", "재발 확인 후 다시 제안").handled()).isEqualTo(1);

        // 해소된 대상은 처리하지 않는다
        jdbc.update("UPDATE check_result SET run_state = 'RESOLVED', status = 'OPEN' WHERE result_id = ?", after);
        assertThat(failure(() -> service.handle(after, "DONE", "근거"))).isEqualTo(HttpStatus.CONFLICT);
    }

    /** 잘못 처리한 것은 관리자가 사유를 적고 미처리로 되돌린다(그룹은 함께). 처리 기록은 감사 이력에 남는다 */
    @Test
    void adminReopensWrongHandlingWithReason() throws Exception {
        long g19 = result("CHK-005", "DEMO19");
        long g20 = result("CHK-005", "DEMO20");
        service.handle(g19, "EXCEPT", "잘못 누름");
        assertThat(row(g20)).containsEntry("status", "EXCEPT");

        mvc.perform(put("/api/checks/{id}/reopen", g19).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"잘못 처리\"}")
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/checks/{id}/reopen", g19).contentType(MediaType.APPLICATION_JSON).content("{}")
                        .with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/checks/{id}/reopen", g19).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"정상(예외)로 잘못 닫음\"}").with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.handled").value(2));
        assertThat(row(g19)).containsEntry("status", "OPEN").containsEntry("note", null).containsEntry("handled_by", null);
        assertThat(row(g20)).containsEntry("status", "OPEN");
        assertThat(audits(String.valueOf(g19))).isEqualTo(1);   // 처리 기록은 그대로
        assertThat(jdbc.queryForObject("SELECT detail FROM audit_log WHERE action = 'CHECK_REOPEN' AND target_id = ?",
                String.class, String.valueOf(g20))).contains("정상(예외) → 미처리", "잘못 닫음");
        mvc.perform(put("/api/checks/{id}/reopen", g19).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"한 번 더\"}").with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void bulkHandlesEachAndGroupsTogether() {
        long g19 = result("CHK-005", "DEMO19");
        long g20 = result("CHK-005", "DEMO20");
        List<Long> chk004 = jdbc.queryForList("SELECT result_id FROM check_result WHERE rule_id = 'CHK-004' ORDER BY result_id",
                Long.class);
        assertThat(chk004).hasSize(3);
        service.handle(chk004.get(0), "DONE", "먼저 처리");

        assertThat(failure(() -> service.handleBulk(List.of(), "DONE", "근거"))).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure(() -> service.handleBulk(null, "DONE", "근거"))).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure(() -> service.handleBulk(List.of(g19), "DONE", ""))).isEqualTo(HttpStatus.BAD_REQUEST);

        // CHK-004 셋(하나는 이미 처리) + CHK-005 그룹의 한 원내코드 + 없는 번호 → 그룹 둘 다 처리
        HandleResult r = service.handleBulk(Arrays.asList(chk004.get(0), chk004.get(1), chk004.get(2), g19, -5L, g19, null),
                "EXCEPT", "양도양수 안내 확인, 병원 재고 사용 중");
        assertThat(r.handled()).isEqualTo(4);
        assertThat(r.handledIds()).containsExactlyInAnyOrder(chk004.get(1), chk004.get(2), g19, g20);
        assertThat(r.skipped()).isEqualTo(2);   // 이미 처리 1 + 없는 번호 1
        assertThat(row(g20)).containsEntry("status", "EXCEPT").containsEntry("handled_by", "staff1");
        assertThat(row(chk004.get(0))).containsEntry("status", "DONE").containsEntry("note", "먼저 처리");
        assertThat(audits(String.valueOf(g20))).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT detail FROM audit_log WHERE action = 'CHECK_HANDLE' AND target_id = ?",
                String.class, String.valueOf(g20))).startsWith("일괄 처리 CHK-005 DEMO20 (그룹 ");

        // 그룹 하나 처리 → 한 건 처리도 그룹 전체
        jdbc.update("UPDATE check_result SET status = 'OPEN' WHERE result_id IN (?, ?)", g19, g20);
        assertThat(service.handle(g20, "DONE", "한 코드로 정리").handledIds()).containsExactlyInAnyOrder(g19, g20);

        RuleTab t5 = check.tabs().stream().filter(t -> t.ruleId().equals("CHK-005")).findFirst().orElseThrow();
        RuleTab t4 = check.tabs().stream().filter(t -> t.ruleId().equals("CHK-004")).findFirst().orElseThrow();
        assertThat(t5.active()).isEqualTo(1);
        assertThat(t5.openCount()).isZero();
        assertThat(t4.openCount()).isZero();

        // 거르기: 상태·우선 검토
        assertThat(check.results("CHK-004", false, "EXCEPT", false)).hasSize(2);
        assertThat(check.results("CHK-004", false, "DONE", false)).hasSize(1);
        assertThat(check.results("CHK-004", false, "OPEN", false)).isEmpty();
        assertThat(check.results("CHK-004", false, "아무거나", false)).hasSize(3);
        assertThat(check.results("CHK-003", false, null, true)).singleElement()
                .satisfies(x -> assertThat(x.row().hospCode()).isEqualTo("DEMO14"));

        // 화면 쪽 나누기: 건수는 거른 조건 그대로, 없는 쪽 번호는 마지막 쪽으로
        var page = check.resultPage("CHK-004", false, "EXCEPT", false, false, null, 99);
        assertThat(page.total()).isEqualTo(2);
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.items()).hasSize(2);

        // 원내코드 검색: 그 품목 것만(건수도 같은 조건)
        var one = check.resultPage("CHK-003", false, null, false, false, " DEMO14 ", 1);
        assertThat(one.total()).isEqualTo(1);
        assertThat(one.items()).singleElement().satisfies(x -> assertThat(x.row().hospCode()).isEqualTo("DEMO14"));
    }

    @Test
    void apiAndScreenForStaffAndAdminOnly() throws Exception {
        long urgent = result("CHK-003", "DEMO14");
        long after = result("CHK-003", "DEMO15");
        String body = "{\"status\":\"DONE\",\"note\":\"후속 코드 제안\"}";

        mvc.perform(put("/api/checks/{id}", urgent).contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/checks/{id}", urgent).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\",\"note\":\"\"}").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("근거")));
        mvc.perform(put("/api/checks/{id}", urgent).contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.handled").value(1))
                .andExpect(jsonPath("$.status").value("DONE"));
        mvc.perform(put("/api/checks/{id}", urgent).contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/checks/{id}", 999999999L).contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/checks/bulk").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + urgent + "," + after + "],\"status\":\"EXCEPT\",\"note\":\"일괄\"}")
                        .with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.handled").value(1))
                .andExpect(jsonPath("$.skipped").value(1));
        mvc.perform(get("/api/checks").param("rule", "CHK-003").param("status", "EXCEPT")
                        .with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].row.note").value("일괄"));

        // 품목 상세의 점검 탭에도 처리 상태와 근거가 보인다
        long item14 = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = 'DEMO14'", Long.class);
        mvc.perform(get("/items").param("id", String.valueOf(item14)).param("tab", "check")
                        .with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("후속 코드 제안")));

        // 화면: 담당자는 고르기 칸과 처리 폼, 승인자는 보기만
        mvc.perform(get("/checks").param("rule", "CHK-003").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("고른 대상 처리")))
                .andExpect(content().string(containsString("후속 코드 제안")))
                .andExpect(content().string(containsString("조치 완료")));
        mvc.perform(get("/checks").param("rule", "CHK-005").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("DEMO19")))
                .andExpect(content().string(not(containsString("고른 대상 처리"))))
                .andExpect(content().string(not(containsString("name=\"ids\""))));
        mvc.perform(get("/checks").param("rule", "CHK-005").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("그룹 고르기")));
        mvc.perform(get("/checks").param("rule", "CHK-004").param("status", "OPEN").param("urgent", "true")
                        .with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("DEMO16")))
                .andExpect(content().string(not(containsString("DEMO17"))));

        long g19 = result("CHK-005", "DEMO19");
        mvc.perform(post("/checks/handle").param("ids", String.valueOf(g19)).param("status", "DONE")
                        .param("note", "한 코드로 정리").param("rule", "CHK-005").param("filterStatus", "OPEN")
                        .with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/checks/handle").param("ids", String.valueOf(g19)).param("status", "DONE").param("note", " ")
                        .param("rule", "CHK-005").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(redirectedUrl("/checks?rule=CHK-005"))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/checks/handle").param("ids", String.valueOf(g19)).param("status", "DONE")
                        .param("note", "한 코드로 정리").param("rule", "CHK-005").param("filterStatus", "OPEN")
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(redirectedUrl("/checks?rule=CHK-005&status=OPEN"))
                .andExpect(r -> assertThat(((HandleResult) r.getFlashMap().get("handled")).handled()).isEqualTo(2));
        assertThat(row(result("CHK-005", "DEMO20"))).containsEntry("status", "DONE");
    }
}
