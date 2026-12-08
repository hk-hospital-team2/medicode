package kr.medicode.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import kr.medicode.link.LinkAutoService;
import kr.medicode.review.ProposalViews.ApproveResult;
import kr.medicode.review.ProposalViews.Check;
import kr.medicode.review.ProposalViews.ProposalDetail;

/**
 * 연결 변경 제안·승인·반려(MDC-012, MDC-002 제안자 ≠ 결재자, T-03·15~17). 발판 데이터(DEMO01~20)로 점검을 한 번 돌린 뒤
 * DEMO16(CHK-004 양도양수 종료, 후속 제품 제품코드 990000669)을 후속 코드로 바꾸는 흐름을 본다.
 */
@MedicodeTest
@Transactional
class ProposalTests {

    @Autowired
    DataSource dataSource;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LinkAutoService link;

    @Autowired
    CheckService check;

    @Autowired
    ProposalService service;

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
        as("staff1", "STAFF");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    static void as(String login, String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    long item(String hospCode) {
        return jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = ?", Long.class, hospCode);
    }

    long result(String rule, String hospCode) {
        return jdbc.queryForObject("""
                SELECT c.result_id FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id
                 WHERE c.rule_id = ? AND h.hosp_code = ?""", Long.class, rule, hospCode);
    }

    String currentCode(String hospCode) {
        return jdbc.queryForObject("SELECT l.ins_code FROM item_link l JOIN hospital_item h ON h.item_id = l.item_id "
                + "WHERE h.hosp_code = ? AND l.is_current = TRUE", String.class, hospCode);
    }

    HttpStatus failure(Runnable r) {
        try {
            r.run();
        } catch (ProposalException e) {
            return e.status();
        }
        return HttpStatus.OK;
    }

    String changesCsv(String status) {
        try {
            return mvc.perform(get("/export/changes.csv").param("status", status).with(user("approver1").roles("APPROVER")))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    int audits(String action, long proposalId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = ? AND target_id = ?", Integer.class,
                action, String.valueOf(proposalId));
    }

    @Test
    void proposeApproveReplacesLinkKeepsOldAndRechecks() {
        long i16 = item("DEMO16");
        long src = result("CHK-004", "DEMO16");
        long i15 = item("DEMO15");
        assertThat(currentCode("DEMO16")).isEqualTo("990000616");

        // 입력 확인
        assertThat(failure(() -> service.create(i16, "99000066", "근거", null))).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure(() -> service.create(i16, "990000616", "근거", null))).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure(() -> service.create(i16, "990000669", " ", null))).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure(() -> service.create(i15, "990000669", "근거", src))).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(failure(() -> service.create(-1L, "990000669", "근거", null))).isEqualTo(HttpStatus.NOT_FOUND);

        long id = service.create(i16, "9900-00669", " CHK-004 후속 제품의 제품코드 ", src);
        assertThat(jdbc.queryForMap("SELECT old_ins_code, new_ins_code, reason, status, source_result_id FROM link_proposal "
                + "WHERE proposal_id = ?", id))
                .containsEntry("old_ins_code", "990000616").containsEntry("new_ins_code", "990000669")
                .containsEntry("reason", "CHK-004 후속 제품의 제품코드").containsEntry("status", "PENDING");
        assertThat(audits("PROPOSAL_CREATE", id)).isEqualTo(1);
        // 품목마다 대기 제안은 하나
        assertThat(failure(() -> service.create(i16, "990000669", "다시", null))).isEqualTo(HttpStatus.CONFLICT);

        ProposalDetail d = service.detail(id, false);
        assertThat(d.mine()).isTrue();
        assertThat(d.precheck().passed()).isTrue();
        assertThat(d.precheck().checks()).extracting(Check::key).containsExactly("FORMAT", "IN_VERSION", "ACTIVE");
        assertThat(d.newStd()).singleElement().satisfies(s -> assertThat(s.company()).isEqualTo("새시연제약"));
        assertThat(d.oldStd()).singleElement().satisfies(s -> assertThat(s.transferEndDate()).isNotNull());

        // 본인 제안은 승인·반려 불가(403), 거부도 감사 기록에 남음(MDC-002)
        assertThat(failure(() -> service.approve(id))).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(failure(() -> service.reject(id, "사유"))).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(audits("ACCESS_DENIED", id)).isEqualTo(2);

        // 다른 사람(승인자)이 승인: 연결 교체·이전 연결 보존·감사·재점검이 한 번에
        as("approver1", "APPROVER");
        assertThat(failure(() -> service.detail(id, false))).isEqualTo(HttpStatus.FORBIDDEN);
        ApproveResult r = service.approve(id);
        assertThat(r.newInsCode()).isEqualTo("990000669");
        assertThat(r.run().triggerType()).isEqualTo("APPROVE");
        assertThat(r.run().resolvedCnt()).isEqualTo(1);
        assertThat(r.remainingRules()).doesNotContain("CHK-004");

        List<Map<String, Object>> links = jdbc.queryForList(
                "SELECT ins_code, link_method, is_current, retired_at, proposal_id, item_seq FROM item_link WHERE item_id = ? "
                        + "ORDER BY link_id", i16);
        assertThat(links).hasSize(2);
        assertThat(links.get(0)).containsEntry("ins_code", "990000616").containsEntry("is_current", false);
        assertThat(links.get(0).get("retired_at")).isNotNull();
        assertThat(links.get(1)).containsEntry("ins_code", "990000669").containsEntry("link_method", "MANUAL")
                .containsEntry("is_current", true).containsEntry("proposal_id", id).containsEntry("item_seq", "202390016");
        assertThat(jdbc.queryForMap("SELECT p.status, u.login_id FROM link_proposal p JOIN app_user u ON u.user_id = p.decided_by "
                + "WHERE p.proposal_id = ?", id)).containsEntry("status", "APPROVED").containsEntry("login_id", "approver1");
        assertThat(jdbc.queryForObject("SELECT precheck_json IS NOT NULL FROM link_proposal WHERE proposal_id = ?",
                Boolean.class, id)).isTrue();
        assertThat(jdbc.queryForObject("SELECT run_state FROM check_result WHERE result_id = ?", String.class, src))
                .isEqualTo("RESOLVED");
        assertThat(audits("PROPOSAL_APPROVE", id)).isEqualTo(1);

        // 승인된 연결 변경 CSV(MDC-023): 이전 → 새 코드, 앞자리 0 보존 형식, 근거 규칙, 승인 때 확인한 기준 판(MDC-029)
        String csv = changesCsv("APPROVED");
        assertThat(csv).startsWith("﻿제안 번호,상태,원내코드,");
        assertThat(csv).contains("\"=\"\"DEMO16\"\"\"", "\"=\"\"990000616\"\"\"", "\"=\"\"990000669\"\"\"", "CHK-004",
                "2023-08-31", "승인");
        assertThat(changesCsv("PENDING")).doesNotContain("990000669");

        // 이미 결재한 제안은 409, 자동 연결을 다시 돌려도 승인한 연결은 그대로
        assertThat(failure(() -> service.approve(id))).isEqualTo(HttpStatus.CONFLICT);
        link.run(versionId);
        assertThat(currentCode("DEMO16")).isEqualTo("990000669");
        assertThat(jdbc.queryForObject("SELECT link_method FROM item_link WHERE item_id = ? AND is_current = TRUE",
                String.class, i16)).isEqualTo("MANUAL");
    }

    @Test
    void precheckFailsAndRejectNeedsReason() {
        long i15 = item("DEMO15");
        String cancelled = currentCode("DEMO14");   // 모든 포장이 허가 취소
        String ended = currentCode("DEMO18");       // 모든 포장이 양도양수 종료

        long notInVersion = service.create(i15, "990009999", "없는 코드", null);
        as("approver1", "APPROVER");
        assertThat(failure(() -> service.approve(notInVersion))).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(jdbc.queryForObject("SELECT status = 'PENDING' AND precheck_json IS NOT NULL FROM link_proposal "
                + "WHERE proposal_id = ?", Boolean.class, notInVersion)).isTrue();
        assertThat(currentCode("DEMO15")).isEqualTo("990000515");
        assertThat(audits("PROPOSAL_PRECHECK_FAIL", notInVersion)).isEqualTo(1);
        assertThat(service.precheck("990009999").checks()).extracting(Check::passed).containsExactly(true, false, false);
        assertThat(service.precheck("12345").checks()).extracting(Check::passed).containsExactly(false, false, false);
        assertThat(service.precheck(cancelled).checks().get(2).detail()).contains("허가 취소");
        assertThat(service.precheck(ended).checks().get(2).detail()).contains("양도양수");
        assertThat(service.precheck("990000669").passed()).isTrue();

        // 반려는 사유 필수, 반려하면 다시 제안할 수 있다
        assertThat(failure(() -> service.reject(notInVersion, "  "))).isEqualTo(HttpStatus.BAD_REQUEST);
        service.reject(notInVersion, "현재 판에 없는 코드");
        assertThat(jdbc.queryForMap("SELECT status, reject_reason FROM link_proposal WHERE proposal_id = ?", notInVersion))
                .containsEntry("status", "REJECTED").containsEntry("reject_reason", "현재 판에 없는 코드");
        assertThat(failure(() -> service.reject(notInVersion, "또"))).isEqualTo(HttpStatus.CONFLICT);
        assertThat(audits("PROPOSAL_REJECT", notInVersion)).isEqualTo(1);

        as("staff1", "STAFF");
        long again = service.create(i15, ended, "다시 제안", null);
        as("admin1", "ADMIN");
        assertThat(failure(() -> service.approve(again))).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(service.list("PENDING")).extracting(ProposalViews.ProposalRow::proposalId).containsExactly(again);
        assertThat(service.list("REJECTED")).extracting(ProposalViews.ProposalRow::proposalId).containsExactly(notInVersion);
        assertThat(service.list("아무거나")).hasSize(2);
    }

    @Test
    void apiAndScreensFollowRoles() throws Exception {
        long i16 = item("DEMO16");
        long src = result("CHK-004", "DEMO16");
        String body = "{\"itemId\":" + i16 + ",\"newInsCode\":\"990000669\",\"reason\":\"후속 제품코드\",\"sourceResultId\":" + src + "}";

        mvc.perform(post("/api/proposals").contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
        String created = mvc.perform(post("/api/proposals").contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(created.replaceAll("\\D*\"id\":(\\d+).*", "$1"));
        mvc.perform(post("/api/proposals").contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("#" + id)));

        // 담당자는 내가 낸 제안만 본다(결과·반려 사유 확인). 다른 담당자에게는 보이지 않는다
        mvc.perform(get("/api/proposals").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.proposalId == " + id + ")]").exists())
                .andExpect(jsonPath("$[?(@.proposedByLogin != 'staff1')]").isEmpty());
        mvc.perform(get("/api/proposals").with(user("staff9").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/proposals").param("status", "PENDING").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].proposalId").value(id));
        mvc.perform(get("/api/proposals/{id}", id).with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mine").value(true))
                .andExpect(jsonPath("$.precheck.checks.length()").value(3))
                // 같은 성분인지는 확인 3가지와 따로, 참고로 함께 보낸다(승인을 막지 않음)
                .andExpect(jsonPath("$.ingredient.level").exists())
                .andExpect(jsonPath("$.ingredient.detail").exists());
        mvc.perform(get("/api/proposals/{id}", id).with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mine").value(false));

        // 승인함 화면: 승인자·관리자만, 확인 3가지와 버튼
        mvc.perform(get("/approvals").with(user("staff1").roles("STAFF")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/approvals").param("id", String.valueOf(id)).with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("DEMO16")))
                .andExpect(content().string(containsString("승인 전 확인")))
                .andExpect(content().string(containsString("통과")))
                .andExpect(content().string(containsString("같은 성분(참고)")))
                .andExpect(content().string(containsString("새시연제약")))
                .andExpect(content().string(containsString("반려 사유")));
        mvc.perform(post("/approvals/{id}/reject", id).param("reason", "").with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(redirectedUrl("/approvals?id=" + id))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/approvals/{id}/approve", id).with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/proposals/{id}/approve", id).with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.triggerType").value("APPROVE"))
                .andExpect(jsonPath("$.newInsCode").value("990000669"));
        mvc.perform(post("/api/proposals/{id}/reject", id).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"늦음\"}")
                        .with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isConflict());
        mvc.perform(get("/approvals").param("status", "APPROVED").param("id", String.valueOf(id))
                        .with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("관리자1")))
                .andExpect(content().string(not(containsString("반려 사유(필수"))));

        // 품목 상세 연결 탭: 담당자에게 제안 폼(점검 결과에서 들어오면 미리 채움), 승인자는 폼 없음
        long i17 = item("DEMO17");
        long src17 = result("CHK-004", "DEMO17");
        mvc.perform(get("/items").param("q", "DEMO17").param("id", String.valueOf(i17)).param("tab", "link")
                        .param("newCode", "990000679").param("from", String.valueOf(src17))
                        .with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"990000679\"")))
                .andExpect(content().string(containsString("name=\"sourceResultId\" value=\"" + src17 + "\"")));
        mvc.perform(get("/items").param("id", String.valueOf(i17)).param("tab", "link").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("name=\"newInsCode\""))));
        mvc.perform(get("/checks").param("rule", "CHK-004").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("후속 코드로 제안")));

        mvc.perform(post("/proposals").param("itemId", String.valueOf(i17)).param("newInsCode", "990000679")
                        .param("reason", "입찰 후보 코드").param("sourceResultId", String.valueOf(src17)).param("q", "DEMO17")
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(redirectedUrl("/items?q=DEMO17&id=" + i17 + "&tab=link"))
                .andExpect(flash().attributeExists("proposed"));
        mvc.perform(post("/proposals").param("itemId", String.valueOf(i17)).param("newInsCode", "990000679")
                        .param("reason", "또").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(flash().attribute("proposalError", containsString("승인을 기다리는 제안")));
        mvc.perform(get("/items").param("id", String.valueOf(i17)).param("tab", "link").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("승인 대기 중인 제안")))
                .andExpect(content().string(not(containsString("name=\"newInsCode\""))));
        mvc.perform(post("/proposals").param("itemId", String.valueOf(i17)).param("newInsCode", "990000679")
                        .param("reason", "x").with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    /** 12-07 업무 흐름 점검(U-01~05): 점검 → 제안 → 돌아가기 → 승인함까지 담당자·승인자가 헤매지 않게 */
    @Test
    void workflowFromCheckToApprovalIsEasyToFollow() throws Exception {
        long i16 = item("DEMO16");
        long src = result("CHK-004", "DEMO16");

        // 점검 목록: 제안 링크가 돌아갈 규칙과 근거 첫 줄을 넘기고, 처리 칸에 고른 건수 자리가 있다(U-01·U-05)
        String checks = mvc.perform(get("/checks").param("rule", "CHK-004").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(checks).contains("back=CHK-004", "reason=CHK-004", "id=\"picked-count\"");

        // 품목 상세: 근거를 미리 채우고 돌아갈 규칙을 폼에 싣는다. 규칙 번호 모양이 아니면 버린다(U-03·U-05)
        mvc.perform(get("/items").param("id", String.valueOf(i16)).param("tab", "link").param("from", String.valueOf(src))
                        .param("back", "CHK-004").param("reason", "CHK-004 양도양수 종료(2026-01-01), 후속 제품 시연약의 제품코드")
                        .with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("CHK-004 양도양수 종료(2026-01-01), 후속 제품 시연약의 제품코드</textarea>")))
                .andExpect(content().string(containsString("name=\"back\" value=\"CHK-004\"")));
        mvc.perform(get("/items").param("id", String.valueOf(i16)).param("tab", "link").param("back", "javascript:alert(1)")
                        .with(user("staff1").roles("STAFF")))
                .andExpect(content().string(not(containsString("name=\"back\""))));

        // 제안을 내면 그 규칙 목록으로 돌아가는 링크(U-03)
        mvc.perform(post("/proposals").param("itemId", String.valueOf(i16)).param("newInsCode", "990000669")
                        .param("reason", "후속 제품코드").param("sourceResultId", String.valueOf(src)).param("back", "CHK-004")
                        .with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(flash().attribute("backRule", "CHK-004"));
        long id = jdbc.queryForObject("SELECT proposal_id FROM link_proposal WHERE item_id = ? AND status = 'PENDING'", Long.class, i16);
        mvc.perform(get("/items").param("id", String.valueOf(i16)).param("tab", "link").flashAttr("proposed", id)
                        .flashAttr("backRule", "CHK-004").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("점검 결과(CHK-004)로 돌아가기")));

        // 점검 목록에는 '제안 #n 승인 대기'가 보이고 그 품목엔 제안 링크가 다시 안 나온다(U-02)
        String after = mvc.perform(get("/checks").param("rule", "CHK-004").with(user("staff1").roles("STAFF")))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(after).contains("제안 #" + id + " 승인 대기")
                .doesNotContain("id=" + i16 + "&amp;tab=link&amp;newCode");

        // 승인함 목록에 성분명·출발 검토가 보인다(U-04)
        String ingredient = jdbc.queryForObject("SELECT ingredient FROM hospital_item WHERE item_id = ?", String.class, i16);
        mvc.perform(get("/approvals").with(user("approver1").roles("APPROVER")))
                .andExpect(content().string(containsString("출발 검토")))
                .andExpect(content().string(containsString(ingredient)))
                .andExpect(content().string(containsString(">CHK-004</td>")));
    }
}
