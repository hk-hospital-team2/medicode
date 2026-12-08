package kr.medicode.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/**
 * 대시보드(MDC-024, T-28): 카드 숫자가 SQL로 직접 센 값과 같은지.
 * 가짜 품목 4개·연결·검토 대상·제안을 만들고 손으로 센 값과 맞춘다. 시험이 끝나면 되돌린다.
 */
@MedicodeTest
@Transactional
class DashboardTests {

    @Autowired
    DashboardService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    long versionId;
    long runId;

    long item(String hospCode) {
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, is_demo)
                VALUES (?, (SELECT notice_id FROM bid_notice WHERE notice_no = 'TDASH1'), '012345678', TRUE)""", hospCode);
        return jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = ?", Long.class, hospCode);
    }

    void link(long itemId, String method, boolean current) {
        jdbc.update("INSERT INTO item_link (item_id, version_id, ins_code, link_method, is_current) VALUES (?, ?, '012345678', ?, ?)",
                itemId, versionId, method, current);
    }

    void result(String rule, long itemId, String group, String flag, String runState, String status) {
        jdbc.update("""
                INSERT INTO check_result (rule_id, item_id, group_key, cause_value, priority_flag, first_run_id, last_run_id,
                                          run_state, status, is_demo)
                VALUES (?, ?, ?, '가짜 원인', ?, ?, ?, ?, ?, TRUE)""",
                rule, itemId, group, flag, runId, runId, runState, status);
    }

    /** 가짜 판 하나, 공고 하나, 품목 4개, 재점검 한 번. */
    long[] setUp() {
        jdbc.update("UPDATE std_code_version SET is_current = FALSE");
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, row_count, is_current) VALUES ('2092-03-31', 't.csv', 123456, TRUE)");
        versionId = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2092-03-31'", Long.class);
        jdbc.update("""
                INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name)
                VALUES ('TDASH1', '2092-01-01', 'REGULAR', 'REGULAR', 2092, '가짜.xlsx')""");
        jdbc.update("""
                INSERT INTO check_run (trigger_type, version_id, started_at, finished_at, new_cnt, keep_cnt, reopen_cnt, resolved_cnt)
                VALUES ('LOAD', ?, '2092-04-01 09:00:00', '2092-04-01 09:00:05', 5, 2, 1, 3)""", versionId);
        runId = jdbc.queryForObject("SELECT MAX(run_id) FROM check_run", Long.class);
        return new long[] {item("TDASH-A"), item("TDASH-B"), item("TDASH-C"), item("TDASH-D")};
    }

    @Test
    void cardsMatchHandCountedRows() {
        long[] it = setUp();
        link(it[0], "PRODUCT", true);
        link(it[1], "REP", true);
        link(it[2], "NONE", true);              // 연결 안 됨 → 연결률에서 빠짐
        link(it[3], "PRODUCT", false);          // 지난 연결 → 빠짐

        result("CHK-003", it[0], "", "URGENT", "NEW", "OPEN");      // 공고 전, 미처리
        result("CHK-003", it[1], "", "URGENT", "KEEP", "DONE");     // 처리함
        result("CHK-004", it[0], "", "URGENT", "NEW", "OPEN");      // 같은 품목(공고 전 카드는 품목 수)
        result("CHK-004", it[2], "", "AFTER", "REOPEN", "OPEN");
        result("CHK-004", it[3], "", "URGENT", "RESOLVED", "OPEN"); // 해소 → 세지 않음
        result("CHK-005", it[0], "012345678", null, "NEW", "OPEN");  // 한 그룹 3품목, 미처리 1그룹
        result("CHK-005", it[1], "012345678", null, "NEW", "DONE");
        result("CHK-005", it[2], "012345678", null, "NEW", "OPEN");
        result("CHK-005", it[0], "099999999", null, "NEW", "EXCEPT"); // 다른 그룹, 모두 처리
        result("CHK-012", it[0], "", null, "NEW", "OPEN");           // 참고 → 문제 건수 제외

        jdbc.update("""
                INSERT INTO link_proposal (item_id, new_ins_code, reason, proposed_by)
                VALUES (?, '099999999', '가짜 근거', (SELECT user_id FROM app_user WHERE login_id = 'staff1'))""", it[0]);

        Dashboard d = service.summary();
        assertThat(d.cards().itemCount()).isEqualTo(4);
        assertThat(d.cards().linkedCount()).isEqualTo(2);
        assertThat(d.cards().linkRate()).isEqualByComparingTo(new BigDecimal("50.0"));
        assertThat(d.cards().beforeNoticeCount()).isEqualTo(1);    // it[0] 하나(CHK-003·004 둘 다 걸렸어도)
        assertThat(d.cards().pendingProposals()).isEqualTo(1);
        assertThat(d.cards().hasDemo()).isTrue();

        Map<String, RuleCard> rules = d.rules().stream().collect(Collectors.toMap(RuleCard::ruleId, Function.identity()));
        assertThat(rules).hasSize(10);
        assertThat(rules.get("CHK-003")).extracting(RuleCard::total, RuleCard::openCount, RuleCard::urgentOpen)
                .containsExactly(2, 1, 1);
        assertThat(rules.get("CHK-003").doneRate()).isEqualByComparingTo("50");
        assertThat(rules.get("CHK-004")).extracting(RuleCard::total, RuleCard::openCount, RuleCard::urgentOpen)
                .containsExactly(2, 2, 1);
        assertThat(rules.get("CHK-005")).extracting(RuleCard::total, RuleCard::openCount).containsExactly(2, 1);
        assertThat(rules.get("CHK-001").total()).isZero();
        assertThat(rules.get("CHK-001").doneRate()).isNull();

        // 미처리 검토 대상 = CHK-003 1 + CHK-004 2 + CHK-005 1그룹 (CHK-012 제외)
        assertThat(d.problemCount()).isEqualTo(4);
        assertThat(d.problemCount()).isEqualTo(jdbc.queryForObject("""
                SELECT (SELECT COUNT(*) FROM check_result c JOIN check_rule r ON r.rule_id = c.rule_id
                         WHERE r.counts_in_dashboard AND NOT r.count_by_group AND c.run_state <> 'RESOLVED' AND c.status = 'OPEN')
                     + (SELECT COUNT(DISTINCT c.rule_id, c.group_key) FROM check_result c JOIN check_rule r ON r.rule_id = c.rule_id
                         WHERE r.counts_in_dashboard AND r.count_by_group AND c.run_state <> 'RESOLVED' AND c.status = 'OPEN')
                """, Integer.class));

        assertThat(d.latestRun().triggerLabel()).isEqualTo("자동(판 적재·판 바꿈·공고 병합)");
        assertThat(d.latestRun().baseDate()).hasToString("2092-03-31");
        assertThat(d.latestRun()).extracting(LatestRun::newCnt, LatestRun::keepCnt, LatestRun::reopenCnt, LatestRun::resolvedCnt)
                .containsExactly(5, 2, 1, 3);
        assertThat(d.std().rowCount()).isEqualTo(123456);
        assertThat(d.std().changedTotal()).isNull();
    }

    @Test
    void screenAndApiShowTheNumbersToEveryRole() throws Exception {
        long[] it = setUp();
        link(it[0], "PRODUCT", true);
        result("CHK-003", it[0], "", "URGENT", "NEW", "OPEN");

        mvc.perform(get("/").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("시연용 데이터 포함")))
                .andExpect(content().string(containsString("25.0%")))           // 1 / 4
                .andExpect(content().string(containsString("/checks?rule=CHK-003")))
                .andExpect(content().string(containsString("2092-03-31")));
        mvc.perform(get("/api/dashboard").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cards.itemCount").value(4))
                .andExpect(jsonPath("$.problemCount").value(1))
                .andExpect(jsonPath("$.latestRun.newCnt").value(5));
    }

    /** 식약처 공지에 걸린 품목(MDC-027 ③): 해소되지 않은 EXT만, 공지 일자가 최근인 것부터 사유·일자와 함께 */
    @Test
    void mfdsAlertsShowReasonAndDate() throws Exception {
        long[] it = setUp();
        jdbc.update("""
                INSERT INTO mfds_notice (source, notice_key, product_name, company, reason, report_date, raw_json) VALUES
                  ('SUPPLY', 'TDASH-S1', '가짜정10mg', '가짜제약', '원료 수급 문제', '2092-03-01', '{}'),
                  ('RECALL', 'TDASH-R1', '가짜주', '가짜제약', '품질 부적합', '2092-03-20', '{}'),
                  ('RECALL', 'TDASH-R2', '해소된주', '가짜제약', '지난 일', '2092-03-25', '{}')""");
        result("EXT-001", it[0], "", "URGENT", "NEW", "OPEN");
        result("EXT-002", it[1], "", "INFO", "KEEP", "DONE");
        result("EXT-002", it[2], "", "INFO", "RESOLVED", "OPEN");      // 해소: 안 보임
        jdbc.update("""
                UPDATE check_result c JOIN hospital_item h ON h.item_id = c.item_id
                   SET c.mfds_notice_id = (SELECT notice_id FROM mfds_notice WHERE notice_key = CASE h.hosp_code
                        WHEN 'TDASH-A' THEN 'TDASH-S1' WHEN 'TDASH-B' THEN 'TDASH-R1' ELSE 'TDASH-R2' END)
                 WHERE c.rule_id LIKE 'EXT-%'""");

        Dashboard d = service.summary();
        assertThat(d.mfdsItems()).isEqualTo(2);
        assertThat(d.mfdsAlerts()).extracting(MfdsAlert::hospCode).containsExactly("TDASH-B", "TDASH-A");
        assertThat(d.mfdsAlerts().get(0).sourceLabel()).isEqualTo("회수·판매중지");
        assertThat(d.mfdsAlerts().get(1).urgent()).isTrue();

        mvc.perform(get("/").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("식약처 공지에 걸린 품목")))
                .andExpect(content().string(containsString("원료 수급 문제")))
                .andExpect(content().string(containsString("2092-03-01")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("지난 일"))));
        mvc.perform(get("/api/dashboard").with(user("staff1").roles("STAFF")))
                .andExpect(jsonPath("$.mfdsItems").value(2))
                .andExpect(jsonPath("$.mfdsAlerts[1].reason").value("원료 수급 문제"));
    }

    @Test
    void emptyDatabaseShowsGuidanceInsteadOfNumbers() throws Exception {
        assertThat(service.summary().cards().linkRate()).isNull();
        mvc.perform(get("/").with(user("admin1").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("아직 병합된 원내 품목이 없습니다")))
                .andExpect(content().string(containsString("아직 재점검 기록이 없습니다")));
    }

    /** 역할별 오늘 할 일: 담당자는 우선 검토, 승인자는 승인 대기, 관리자는 둘 다와 식약처. 우선 검토는 그 규칙 목록으로 바로 간다 */
    @Test
    void todoShowsWhatEachRoleHasToDo() throws Exception {
        long[] it = setUp();
        result("CHK-003", it[0], "", "URGENT", "NEW", "OPEN");

        mvc.perform(get("/").with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("오늘 할 일")))
                .andExpect(content().string(containsString("우선 검토 미처리")))
                .andExpect(content().string(containsString("/checks?rule=CHK-003&amp;urgent=true&amp;status=OPEN")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("다른 승인자가 결재합니다"))));
        mvc.perform(get("/").with(user("approver1").roles("APPROVER")))
                .andExpect(content().string(containsString("다른 승인자가 결재합니다")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("우선 검토 미처리"))));
        mvc.perform(get("/").with(user("admin1").roles("ADMIN")))
                .andExpect(content().string(containsString("우선 검토 미처리")))
                .andExpect(content().string(containsString("다른 승인자가 결재합니다")))
                .andExpect(content().string(containsString("식약처 공지에 걸린 원내 품목")));
    }

    /** 결재용 출력 머리: 모든 화면에 출력자·기준 판·결재란(담당·검토·승인)이 들어 있고, 화면에서는 숨긴다(app.css @media print) */
    @Test
    void everyScreenCarriesPrintOnlyApprovalHeader() throws Exception {
        mvc.perform(get("/").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("class=\"print-head\"")))
                .andExpect(content().string(containsString("<th>담당</th><th>검토</th><th>승인</th>")))
                .andExpect(content().string(containsString("출력자 <span>staff1</span>")));
    }

    /** 식약처 수집 실패 알림 띠: 마지막 수집이 실패면 모든 화면 위에 까닭과 함께 */
    @Test
    void failedMfdsFetchShowsAlertBarUntilNextSuccess() throws Exception {
        jdbc.update("""
                INSERT INTO mfds_fetch (trigger_type, started_at, finished_at, success, message)
                VALUES ('SCHEDULE', '2092-03-02 06:00:00', '2092-03-02 06:00:05', FALSE, '오류 응답 30: SERVICE KEY IS NOT REGISTERED')""");
        mvc.perform(get("/checks").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(containsString("식약처 공지 수집 실패")))
                .andExpect(content().string(containsString("SERVICE KEY IS NOT REGISTERED")));
    }

    /** 실패 뒤 다음 수집이 성공하면 띠가 사라진다(같은 트랜잭션의 MyBatis 캐시를 피하려고 따로 둔다) */
    @Test
    void alertBarDisappearsAfterNextSuccess() throws Exception {
        jdbc.update("""
                INSERT INTO mfds_fetch (trigger_type, started_at, finished_at, success, message) VALUES
                  ('SCHEDULE', '2092-03-02 06:00:00', '2092-03-02 06:00:05', FALSE, '오류 응답 30'),
                  ('MANUAL', '2092-03-02 09:00:00', '2092-03-02 09:01:00', TRUE, NULL)""");
        mvc.perform(get("/checks").with(user("staff1").roles("STAFF")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("식약처 공지 수집 실패"))));
    }
}
