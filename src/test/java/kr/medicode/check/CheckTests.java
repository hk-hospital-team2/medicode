package kr.medicode.check;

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

import java.util.List;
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
 * 점검 규칙(MDC-013~016)과 재점검 구분(MDC-020). 작은 가짜 판(기준일 2091-08-31)과 공고(2091-04-21), 원내 품목 10개로
 * 규칙·우선 표시·후속 코드 근거를 하나씩 맞춘다. 실제 1,803개 결과(CHK-001 17 · CHK-003 7 · CHK-004 31 · CHK-005 9그룹)는
 * 시험용 앱에서 실제 파일로 확인한다.
 */
@MedicodeTest
@Transactional
@WithMockUser(username = "staff1", roles = "STAFF")
class CheckTests {

    @Autowired
    CheckService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    long versionId;

    void std(String std, String product, String seq, String company, String spec, String cancel, String transferEnd) {
        jdbc.update("""
                INSERT INTO std_code (version_id, std_code, rep_code, product_code, item_seq, product_name, company,
                                      company_norm, spec, cancel_date, transfer_end_date, raw_line)
                VALUES (?, ?, NULL, ?, ?, ?, ?, ?, ?, ?, ?, '가짜 줄')""",
                versionId, std, product, seq, company + " 가짜정", company, CompanyNames.normalize(company), spec, cancel,
                transferEnd);
    }

    void item(String hospCode, String insCode, String spec, String raw, String cands) {
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, spec, ingredient, is_demo)
                VALUES (?, (SELECT notice_id FROM bid_notice WHERE notice_no = '99802'), ?, ?, '가짜성분', TRUE)""",
                hospCode, insCode, spec);
        jdbc.update("""
                INSERT INTO bid_item (notice_id, row_no, hosp_code, ins_code_raw, ins_code, spec, cand_codes)
                VALUES ((SELECT notice_id FROM bid_notice WHERE notice_no = '99802'),
                        (SELECT COALESCE(MAX(b.row_no), 0) + 1 FROM bid_item b
                          WHERE b.notice_id = (SELECT notice_id FROM bid_notice WHERE notice_no = '99802')), ?, ?, ?, ?, ?)""",
                hospCode, raw, insCode, spec, cands);
    }

    Map<String, Object> result(String rule, String hospCode) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT c.cause_value, c.priority_flag, c.run_state, c.status, c.group_key,
                       JSON_VALUE(c.detail_json, '$.newCodeBasis') AS basis, JSON_VALUE(c.detail_json, '$.newCode') AS new_code,
                       JSON_VALUE(c.detail_json, '$.successor.stdCode') AS succ_std
                  FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id
                 WHERE c.rule_id = ? AND h.hosp_code = ?""", rule, hospCode);
        return rows.isEmpty() ? null : rows.get(0);
    }

    List<String> hits(String rule) {
        return jdbc.queryForList("""
                SELECT h.hosp_code FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id
                 WHERE c.rule_id = ? AND h.hosp_code LIKE 'CTEST%' AND c.run_state <> 'RESOLVED' ORDER BY h.hosp_code""",
                String.class, rule);
    }

    @BeforeEach
    void data() {
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, row_count) VALUES ('2091-08-31', 'fake.csv', 9)");
        versionId = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2091-08-31'", Long.class);
        jdbc.update("""
                INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name)
                VALUES ('99802', '2091-04-21', 'REGULAR', 'REGULAR', 2091, '가짜.xlsx')""");

        std("8807100000014", "710000001", "209100001", "가짜제약", "10mg", "2090-12-01", null);   // 공고 전 취소
        std("8807100000021", "710000002", "209100002", "가짜제약", "10mg", "2091-06-01", null);   // 공고 후 취소
        std("8807200000013", "720000001", "209100005", "옛제약", "10mg", null, "2090-12-31");      // 공고 전 양도양수 종료
        std("8807200000990", "720000099", "209100005", "새제약", "10밀리그램 10mg", null, null);     // └ 후속(제품코드 있음)
        std("8807300000012", "730000001", "209100006", "옛제약", "5mg", null, "2090-12-31");       // 공고 전 종료, 입찰 후보 다른 코드
        std("8807310000052", null, "209100006", "새제약", "5mg", null, null);                      // └ 후속(제품코드 없음)
        std("8807400000011", "740000001", "209100007", "옛제약", "1g", null, "2091-05-01");        // 공고 후 종료, 후속 없음
        std("8807500000010", "750000001", "209100008", "가짜제약", "1g", null, null);              // 정상(같은 코드 두 품목)
        std("8807600000019", "760000001", "209100009", "가짜제약", "1g", null, null);              // 정상

        item("CTEST01", null, "10mg", "없음", null);                 // CHK-001
        item("CTEST02", "719999999", "10mg", "719999999", null);     // CHK-002
        item("CTEST03", "710000001", "10mg", "710000001", null);     // CHK-003 우선 검토
        item("CTEST04", "710000002", "10mg", "710000002", null);     // CHK-003 공고 후
        item("CTEST05", "720000001", "10mg", "720000001", null);     // CHK-004 우선 검토 → 후속 제품코드
        item("CTEST06", "730000001", "5mg", "730000001", "730000001,731000005"); // CHK-004 전환 중 → 입찰 후보
        item("CTEST07", "740000001", "1g", "740000001", null);       // CHK-004 공고 후 → 확인 필요
        item("CTEST08", "750000001", "1g", "750000001", null);       // CHK-005
        item("CTEST09", "750000001", "1g", "750000001", null);       // CHK-005
        item("CTEST10", "760000001", "1g", "760000001", null);       // 문제 없음
    }

    @Test
    void findsEachRuleWithFlagsAndSuccessorBasis() {
        CheckRunResult r = service.run("MANUAL", versionId);

        assertThat(r.baseDate()).hasToString("2091-08-31");
        assertThat(hits("CHK-001")).containsExactly("CTEST01");
        assertThat(hits("CHK-002")).containsExactly("CTEST02");
        assertThat(hits("CHK-003")).containsExactly("CTEST03", "CTEST04");
        assertThat(hits("CHK-004")).containsExactly("CTEST05", "CTEST06", "CTEST07");
        assertThat(hits("CHK-005")).containsExactly("CTEST08", "CTEST09");

        assertThat(result("CHK-001", "CTEST01")).containsEntry("cause_value", "없음").containsEntry("run_state", "NEW")
                .containsEntry("status", "OPEN");
        assertThat(result("CHK-003", "CTEST03")).containsEntry("priority_flag", "URGENT")
                .containsEntry("cause_value", "710000001|2090-12-01");
        assertThat(result("CHK-003", "CTEST04")).containsEntry("priority_flag", "AFTER");

        assertThat(result("CHK-004", "CTEST05")).containsEntry("priority_flag", "URGENT").containsEntry("basis", "PRODUCT")
                .containsEntry("new_code", "720000099").containsEntry("succ_std", "8807200000990");
        assertThat(result("CHK-004", "CTEST06")).containsEntry("priority_flag", "SWITCHING").containsEntry("basis", "BID")
                .containsEntry("new_code", "731000005");
        assertThat(result("CHK-004", "CTEST07")).containsEntry("priority_flag", "AFTER").containsEntry("basis", "CHECK");
        assertThat(result("CHK-004", "CTEST07").get("new_code")).isNull();

        assertThat(result("CHK-005", "CTEST08")).containsEntry("group_key", "750000001")
                .containsEntry("cause_value", "750000001|CTEST08,CTEST09");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'CHECK_RUN' AND target_id = ?",
                Integer.class, String.valueOf(r.runId()))).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT finished_at IS NOT NULL FROM check_run WHERE run_id = ?", Boolean.class,
                r.runId())).isTrue();

        assertThat(service.results("CHK-004", false)).filteredOn(x -> "CTEST05".equals(x.row().hospCode())).singleElement()
                .satisfies(x -> {
                    assertThat(x.detail()).containsEntry("newCodeBasis", "PRODUCT").containsEntry("transferEndDate", "2090-12-31");
                    assertThat(x.row().flagLabel()).isEqualTo("우선 검토");
                    assertThat(x.row().demo()).isTrue();
                });
    }

    @Test
    void recheckKeepsReopensAndResolvesWithoutTouchingOtherRules() {
        service.run("MANUAL", versionId);
        // 식약처 규칙 결과(다른 기능이 만든 것)는 이 엔진이 건드리지 않는다
        jdbc.update("INSERT INTO check_run (trigger_type, version_id) VALUES ('MFDS', ?)", versionId);
        long mfdsRun = jdbc.queryForObject("SELECT MAX(run_id) FROM check_run", Long.class);
        jdbc.update("""
                INSERT INTO check_result (rule_id, item_id, cause_value, first_run_id, last_run_id)
                VALUES ('EXT-001', (SELECT item_id FROM hospital_item WHERE hosp_code = 'CTEST10'), '공급중단', ?, ?)""",
                mfdsRun, mfdsRun);

        service.run("MANUAL", versionId);
        assertThat(result("CHK-003", "CTEST03")).containsEntry("run_state", "KEEP");
        assertThat(result("CHK-005", "CTEST09")).containsEntry("run_state", "KEEP");

        // 처리한 대상의 원인 값이 바뀌면 재발 → 미처리로
        jdbc.update("UPDATE check_result c JOIN hospital_item h ON h.item_id = c.item_id SET c.status = 'DONE' "
                + "WHERE c.rule_id = 'CHK-003' AND h.hosp_code = 'CTEST03'");
        jdbc.update("UPDATE std_code SET cancel_date = '2090-11-01' WHERE version_id = ? AND std_code = '8807100000014'", versionId);
        // 취소가 풀림 → 해소, 승인으로 CTEST09 연결이 바뀜 → CHK-005 그룹 해소
        jdbc.update("UPDATE std_code SET cancel_date = NULL WHERE version_id = ? AND std_code = '8807100000021'", versionId);
        jdbc.update("""
                INSERT INTO item_link (item_id, version_id, ins_code, link_method)
                VALUES ((SELECT item_id FROM hospital_item WHERE hosp_code = 'CTEST09'), ?, '760000001', 'MANUAL')""",
                versionId);
        CheckRunResult third = service.run("APPROVE", versionId);
        assertThat(result("CHK-003", "CTEST03")).containsEntry("run_state", "REOPEN").containsEntry("status", "OPEN")
                .containsEntry("cause_value", "710000001|2090-11-01");
        assertThat(result("CHK-003", "CTEST04")).containsEntry("run_state", "RESOLVED");
        assertThat(result("CHK-005", "CTEST08")).containsEntry("run_state", "RESOLVED");
        assertThat(result("CHK-005", "CTEST09")).containsEntry("run_state", "RESOLVED");
        assertThat(hits("CHK-005")).containsExactly("CTEST09", "CTEST10");    // 새 그룹 760000001
        assertThat(result("CHK-005", "CTEST10")).containsEntry("group_key", "760000001").containsEntry("run_state", "NEW");
        assertThat(third.reopenCnt()).isGreaterThanOrEqualTo(1);
        assertThat(third.resolvedCnt()).isGreaterThanOrEqualTo(3);

        // 해소됐다가 다시 나오면 재발
        jdbc.update("UPDATE std_code SET cancel_date = '2091-06-01' WHERE version_id = ? AND std_code = '8807100000021'", versionId);
        service.run("MANUAL", versionId);
        assertThat(result("CHK-003", "CTEST04")).containsEntry("run_state", "REOPEN").containsEntry("status", "OPEN");

        assertThat(result("EXT-001", "CTEST10")).containsEntry("run_state", "NEW").containsEntry("status", "OPEN");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id "
                + "WHERE h.hosp_code LIKE 'CTEST%'", Integer.class)).isEqualTo(12);   // 규칙 9 + 식약처 1 + 새 그룹 2, 행을 지우지 않음

        assertThatThrownBy(() -> service.run("MANUAL", -1L))
                .isInstanceOf(CheckException.class)
                .satisfies(e -> assertThat(((CheckException) e).status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void screenForEveryoneRunForStaffAndAdmin() throws Exception {
        jdbc.update("UPDATE std_code_version SET is_current = (version_id = ?)", versionId);

        mvc.perform(post("/api/checks/run").with(user("staff1").roles("STAFF")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseDate").value("2091-08-31"))
                .andExpect(jsonPath("$.triggerType").value("MANUAL"));
        mvc.perform(post("/api/checks/run").with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/checks/run").with(user("approver1").roles("APPROVER")).with(csrf()))
                .andExpect(status().isForbidden());

        mvc.perform(get("/checks").param("rule", "CHK-004").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("CTEST05")))
                .andExpect(content().string(containsString("우선 검토")))
                .andExpect(content().string(containsString("전환 중")))
                .andExpect(content().string(containsString("720000099")))
                .andExpect(content().string(containsString("확인 필요")))
                .andExpect(content().string(containsString("시연용 데이터")));
        mvc.perform(get("/checks").param("rule", "CHK-005").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("CTEST09")))
                .andExpect(content().string(containsString("그룹 · ")));
        mvc.perform(get("/checks").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("CTEST01")));
        mvc.perform(get("/api/checks").param("rule", "CHK-003").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.row.hospCode == 'CTEST03')].detail.cancelDate").value("2090-12-01"));
        mvc.perform(get("/api/checks/summary").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.ruleId == 'CHK-005')].countByGroup").value(true));
        mvc.perform(get("/api/checks/runs/latest").with(user("approver1").roles("APPROVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.triggerType").value("MANUAL"));
        mvc.perform(post("/checks/run").param("rule", "CHK-004").with(user("admin1").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
    }
}
