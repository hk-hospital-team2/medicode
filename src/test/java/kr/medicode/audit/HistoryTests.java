package kr.medicode.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import kr.medicode.MedicodeTest;

/** 이력·작업 기록(SCR-10, HIST-001~003, MDC-022): 모든 역할이 조회만 하고, 작업 기록은 관리자만, 권한 거부도 남는다. */
@MedicodeTest
class HistoryTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    AuditService audit;

    @Autowired
    AuditQueryService query;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void everyRoleSeesHistoryAndCanFilter() throws Exception {
        audit.recordAs("hist-tester", "LOGIN_FAIL", "이력 시험 HIST-MARK", "10.0.0.9");

        for (String[] u : new String[][] {{"staff1", "STAFF"}, {"approver1", "APPROVER"}, {"admin1", "ADMIN"}}) {
            mvc.perform(get("/history").param("target", "HIST-MARK").with(user(u[0]).roles(u[1])))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("이력 시험 HIST-MARK")))
                    .andExpect(content().string(containsString("로그인 실패")));
        }

        mvc.perform(get("/api/audit").param("user", "hist-tester").param("action", "LOGIN_FAIL")
                        .with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.rows[0].detail").value("이력 시험 HIST-MARK"))
                .andExpect(jsonPath("$.rows[0].clientIp").value("10.0.0.9"))
                // /app 처리이력도 기존 화면과 같은 말로 보이게 읽기 좋은 이름을 함께 보낸다
                .andExpect(jsonPath("$.rows[0].actionLabel").value("로그인 실패"))
                .andExpect(jsonPath("$.rows[0].targetLabel").exists())
                .andExpect(jsonPath("$.rows[0].detailText").value("이력 시험 HIST-MARK"));
        // 업무만(WORK): 로그인·로그인 실패는 빼고 본다(/app 처리이력 기본)
        audit.recordAs("hist-tester", "CHECK_HANDLE", "이력 시험 업무 HIST-MARK", "10.0.0.9");
        mvc.perform(get("/api/audit").param("user", "hist-tester").param("action", "WORK")
                        .with(user("staff1").roles("STAFF")))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.rows[0].action").value("CHECK_HANDLE"));
        // /app 처리이력의 작업 고르기: 남은 작업 종류를 화면 이름과 함께
        mvc.perform(get("/api/audit/actions").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'LOGIN_FAIL')].label").value("로그인 실패"));
        // 접속 IP는 관리자만: 담당자에게는 API·화면 모두 IP가 비어 나간다
        mvc.perform(get("/api/audit").param("user", "hist-tester").param("action", "LOGIN_FAIL")
                        .with(user("staff1").roles("STAFF")))
                .andExpect(jsonPath("$.rows[0].detail").value("이력 시험 HIST-MARK"))
                .andExpect(jsonPath("$.rows[0].clientIp").doesNotExist());
        mvc.perform(get("/history").param("target", "HIST-MARK").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(not(containsString("10.0.0.9"))));

        // 기간 밖이면 안 나온다. 끝일이 시작일보다 앞이어도 바꿔서 본다
        LocalDate today = LocalDate.now();
        assertThat(query.logs(AuditQueryService.filter("hist-tester", null, today.minusDays(3), today.minusDays(2), null), 1)
                .total()).isZero();
        assertThat(query.logs(AuditQueryService.filter("hist-tester", null, today, today.minusDays(1), null), 1)
                .total()).isEqualTo(2);   // 로그인 실패 1 + 업무 1
    }

    @Test
    void jobsAreForAdminAndDenialIsRecorded() throws Exception {
        mvc.perform(get("/api/jobs").with(user("admin1").roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/history").with(user("admin1").roles("ADMIN")))
                .andExpect(content().string(containsString("작업 기록")));
        mvc.perform(get("/history").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(not(containsString("작업 기록 <span"))));

        long before = deniedCount();
        mvc.perform(get("/api/jobs").with(user("staff1").roles("STAFF"))).andExpect(status().isForbidden());
        assertThat(deniedCount()).isEqualTo(before + 1);
        assertThat(jdbc.queryForObject("SELECT detail FROM audit_log WHERE action = 'ACCESS_DENIED' AND target_type = 'URL'"
                + " ORDER BY audit_id DESC LIMIT 1", String.class)).isEqualTo("GET /api/jobs");
    }

    /** 로그인 화면에 아주 긴 아이디를 넣어도 실패 기록이 남는다(12-08 보안 입력 QA: 전에는 열이 넘쳐 500) */
    @Test
    void longValuesAreClippedNotLost() {
        String longId = "<img src=x onerror=alert(1)>".repeat(10);          // 270자
        audit.recordAs(longId, "LOGIN_FAIL", "bad", "10.0.0.7");
        var row = jdbc.queryForMap("SELECT actor_login, target_id FROM audit_log WHERE client_ip = '10.0.0.7' "
                + "ORDER BY audit_id DESC LIMIT 1");
        assertThat((String) row.get("actor_login")).hasSize(50).endsWith("…").startsWith("<img src=x");
        assertThat((String) row.get("target_id")).hasSize(100).endsWith("…");
        assertThat(AuditService.clip("가나다", 3)).isEqualTo("가나다");
        assertThat(AuditService.clip("가나다라", 3)).isEqualTo("가나…");
        assertThat(AuditService.clip(null, 3)).isNull();
    }

    @Test
    void thereIsNoWayToChangeHistory() throws Exception {
        mvc.perform(delete("/api/audit").with(csrf()).with(user("admin1").roles("ADMIN")))
                .andExpect(status().isMethodNotAllowed());
    }

    private long deniedCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'ACCESS_DENIED' AND target_type = 'URL'"
                + " AND actor_login = 'staff1'", Long.class);
    }

    /** 이력의 대상·내용·IP를 읽기 좋게 보여 주고, 볼 수 있는 화면에만 링크를 건다(12-07 U-08·U-13) */
    @Test
    void historyReadsLikeSentences() throws Exception {
        audit.recordFor("hist-reader", "PROPOSAL_CREATE", "LINK_PROPOSAL", "987654", "HIST-READ 규칙별 {CHK-001=18, CHK-002=3}");
        audit.recordAs("hist-reader", "LOGIN", "HIST-READ 로그인", "0:0:0:0:0:0:0:1");

        String approver = mvc.perform(get("/history").param("user", "hist-reader").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(approver).contains("제안 #987654", "/approvals?status=ALL&amp;id=987654", "규칙별 CHK-001 18 · CHK-002 3",
                        "사용자 hist-reader")
                .doesNotContain("{CHK-001=18", ">LINK_PROPOSAL<");

        // 접속 IP는 관리자 화면에만(이 PC 접속은 읽기 좋게)
        assertThat(approver).doesNotContain("이 PC (localhost)", "<th>IP</th>");
        assertThat(mvc.perform(get("/history").param("user", "hist-reader").with(user("admin1").roles("ADMIN")))
                .andReturn().getResponse().getContentAsString()).contains("이 PC (localhost)", "<th>IP</th>");

        // 담당자는 승인함을 못 보므로 링크 없이 글자만
        String staff = mvc.perform(get("/history").param("user", "hist-reader").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(staff).contains("제안 #987654").doesNotContain("/approvals?status=ALL&amp;id=987654");
    }

    @Test
    void readableKeepsPlainTextAndDropsEmptyConditions() {
        assertThat(AuditViews.readable("품목 마스터 10행 · 조건 ItemFilter[q=null, check=CHK-004, exitPrevent=false]"))
                .isEqualTo("품목 마스터 10행 · 조건 check=CHK-004");
        assertThat(AuditViews.readable("조건 ItemFilter[q=null, check=null]")).isEqualTo("조건 없음");
        assertThat(AuditViews.readable("우선 표시 {}")).isEqualTo("우선 표시 없음");
        assertThat(AuditViews.readable("XIFGT3: 666300101 → 055500161 (MANUAL)")).isEqualTo("XIFGT3: 666300101 → 055500161 (MANUAL)");
        assertThat(AuditViews.readable(null)).isNull();
        assertThat(new AuditViews.LogRow(1, null, null, null, "MAKER_CHANGE_UPLOAD", "MAKER_CHANGE", null, null, null).targetLabel())
                .isEqualTo("제조사 변경 안내");
        assertThat(new AuditViews.LogRow(1, null, null, null, "CHECK_HANDLE", "CHECK_RESULT", "12", null, null).targetLabel())
                .isEqualTo("점검 대상 12");
    }
}
