package kr.medicode.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import kr.medicode.user.UserMapper;

/** 보안·견고성 점검(세션 H)에서 고친 것들. 시험마다 고치기 전에는 실패하던 상황을 그대로 재현한다. */
@MedicodeTest
@Transactional
class HardeningTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    UserMapper users;

    /** 로그인 창에 50자 넘는 아이디: 감사 INSERT 가 'Data too long' 으로 실패해 500 이 나고 실패 기록이 빠졌다 */
    @Test
    void longLoginIdIsStillAuditedAsFailure() throws Exception {
        String longId = "probe" + "x".repeat(70);
        mvc.perform(formLogin("/login").user(longId).password("wrong"))
                .andExpect(redirectedUrl("/login?error=bad"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'LOGIN_FAIL' AND actor_login = ?",
                Integer.class, longId.substring(0, 49) + "…")).isEqualTo(1);   // AuditService.clip: 49자 + …
    }

    /** 주소 매개변수가 감사 target_id(100자)보다 길면 CSV 내보내기가 500 이었다 */
    @Test
    void longExportParameterDoesNotBreakAudit() throws Exception {
        mvc.perform(get("/export/checks.csv").param("rule", "R".repeat(150)).with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk());
    }

    /**
     * 잠금 우회: 동시에 들어온 실패 요청이 '읽을 때의' 횟수로 잠금을 판정해 이미 걸린 잠금을 NULL 로 덮어썼다.
     * 이제 판정을 SQL 에서 하므로, 늦게 도착한 실패도 걸린 잠금을 풀지 못한다.
     */
    @Test
    void lateFailureNeverClearsExistingLock() {
        LocalDateTime until = LocalDateTime.now().plusMinutes(10).withNano(0);
        jdbc.update("UPDATE app_user SET failed_count = 1, locked_until = ? WHERE login_id = 'approver1'", until);
        users.recordFailure("approver1", 5, LocalDateTime.now(), until.plusMinutes(5));
        assertThat(jdbc.queryForObject("SELECT locked_until FROM app_user WHERE login_id = 'approver1'",
                LocalDateTime.class)).isEqualTo(until);
    }

    @Test
    void failureAtThresholdLocks() {
        jdbc.update("UPDATE app_user SET failed_count = 4, locked_until = NULL WHERE login_id = 'approver1'");
        users.recordFailure("approver1", 5, LocalDateTime.now(), LocalDateTime.now().plusMinutes(10));
        assertThat(jdbc.queryForObject("SELECT locked_until FROM app_user WHERE login_id = 'approver1'",
                LocalDateTime.class)).isAfter(LocalDateTime.now());
        assertThat(jdbc.queryForObject("SELECT failed_count FROM app_user WHERE login_id = 'approver1'", Integer.class))
                .isEqualTo(5);
    }

    /** 잠금이 풀린 뒤 오타 한 번에 바로 다시 잠기던 문제: 풀린 뒤의 실패는 1번째로 다시 센다 */
    @Test
    void failureAfterLockExpiryStartsOver() {
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("UPDATE app_user SET failed_count = 5, locked_until = ? WHERE login_id = 'approver1'", now.minusMinutes(1));
        users.recordFailure("approver1", 5, now, now.plusMinutes(10));
        assertThat(jdbc.queryForObject("SELECT failed_count FROM app_user WHERE login_id = 'approver1'", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT locked_until FROM app_user WHERE login_id = 'approver1'",
                LocalDateTime.class)).isNull();
    }

    /** CSP·Referrer-Policy 가 없었다(기본 X-Frame-Options 등만) */
    @Test
    void securityHeadersAreSent() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                .andExpect(header().string("Content-Security-Policy", containsString("object-src 'none'")))
                .andExpect(header().string("Referrer-Policy", "same-origin"))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    /** page=2147483647: (page-1)*100 이 int 를 넘어 음수 OFFSET → SQL 오류 500 이었다 */
    @Test
    void hugePageNumberIsNotServerError() throws Exception {
        // 목록 SQL 까지 가려면 품목이 하나 이상, 현재 판이 있어야 한다(없으면 쿼리 없이 빈 쪽을 돌려줌)
        jdbc.update("INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name) "
                + "VALUES ('98765432', '2091-01-01', 'ADD', 'ADHOC', 2091, 'h.xlsx')");
        jdbc.update("INSERT INTO hospital_item (hosp_code, first_notice_id) "
                + "SELECT 'HTEST02', notice_id FROM bid_notice WHERE notice_no = '98765432'");
        jdbc.update("UPDATE std_code_version SET is_current = FALSE");
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, is_current) VALUES ('2091-02-02', 'h.csv', TRUE)");
        String max = String.valueOf(Integer.MAX_VALUE);
        mvc.perform(get("/items").param("page", max).with(user("staff1").roles("STAFF"))).andExpect(status().isOk());
        mvc.perform(get("/api/items").param("page", max).with(user("staff1").roles("STAFF"))).andExpect(status().isOk());
        mvc.perform(get("/api/std/search").param("q", "가짜").param("page", max).with(user("staff1").roles("STAFF")))
                .andExpect(status().isOk());
    }

    /** 숫자 자리에 글자: 500 이 아니라 400 */
    @Test
    void nonNumericPageIsBadRequest() throws Exception {
        mvc.perform(get("/api/items").param("page", "abc").with(user("staff1").roles("STAFF")))
                .andExpect(status().isBadRequest());
    }

    /**
     * 품목마다 대기 제안 하나: 서비스는 '찾아보고 넣기'라 [제안] 두 번 누르기에 둘 다 통과했다. 이제 DB가 두 번째를 막는다.
     * 결재가 끝난 제안은 몇 건이든 남을 수 있어야 한다.
     */
    @Test
    void onlyOnePendingProposalPerItem() {
        jdbc.update("INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name) "
                + "VALUES ('98765431', '2091-01-01', 'ADD', 'ADHOC', 2091, 'h.xlsx')");
        long notice = jdbc.queryForObject("SELECT notice_id FROM bid_notice WHERE notice_no = '98765431'", Long.class);
        jdbc.update("INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code) VALUES ('HTEST01', ?, '653100001')", notice);
        long item = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = 'HTEST01'", Long.class);
        long staff = jdbc.queryForObject("SELECT user_id FROM app_user WHERE login_id = 'staff1'", Long.class);
        String insert = "INSERT INTO link_proposal (item_id, old_ins_code, new_ins_code, reason, proposed_by) "
                + "VALUES (?, '653100001', '653100002', '근거', ?)";

        jdbc.update(insert, item, staff);
        assertThatThrownBy(() -> jdbc.update(insert, item, staff)).isInstanceOf(DuplicateKeyException.class);

        jdbc.update("UPDATE link_proposal SET status = 'REJECTED' WHERE item_id = ?", item);
        jdbc.update(insert, item, staff);
        jdbc.update("UPDATE link_proposal SET status = 'REJECTED' WHERE item_id = ? AND status = 'PENDING'", item);
        jdbc.update(insert, item, staff);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM link_proposal WHERE item_id = ?", Integer.class, item))
                .isEqualTo(3);
    }

    /** 품목마다 지금 연결은 하나: 서비스만 지키던 규칙을 DB도 지킨다. 지난 연결은 몇 건이든 남는다 */
    @Test
    void onlyOneCurrentLinkPerItem() {
        jdbc.update("INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name) "
                + "VALUES ('98765432', '2091-01-01', 'ADD', 'ADHOC', 2091, 'h.xlsx')");
        long notice = jdbc.queryForObject("SELECT notice_id FROM bid_notice WHERE notice_no = '98765432'", Long.class);
        jdbc.update("INSERT INTO hospital_item (hosp_code, first_notice_id) VALUES ('HTEST02', ?)", notice);
        long item = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = 'HTEST02'", Long.class);
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, is_current) VALUES ('2091-01-31', 'h.csv', FALSE)");
        long vid = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2091-01-31'", Long.class);
        String insert = "INSERT INTO item_link (item_id, version_id, link_method) VALUES (?, ?, 'NONE')";

        jdbc.update(insert, item, vid);
        assertThatThrownBy(() -> jdbc.update(insert, item, vid)).isInstanceOf(DuplicateKeyException.class);

        jdbc.update("UPDATE item_link SET is_current = FALSE WHERE item_id = ?", item);
        jdbc.update(insert, item, vid);
        jdbc.update("UPDATE item_link SET is_current = FALSE WHERE item_id = ?", item);
        jdbc.update(insert, item, vid);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM item_link WHERE item_id = ?", Integer.class, item)).isEqualTo(3);
    }
}
