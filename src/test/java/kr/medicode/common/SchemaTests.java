package kr.medicode.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;

/** 업무 테이블 마이그레이션(V20261206_0110~0115)이 테이블정의서 v1.2와 맞는지 확인한다. 넣은 행은 시험 끝에 되돌린다. */
@MedicodeTest
@Transactional
class SchemaTests {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void allBusinessTablesExist() {
        List<String> expected = List.of("app_user", "audit_log", "std_code_version", "std_code", "std_compare",
                "bid_notice", "bid_item", "hospital_item", "year_list", "maker_change", "mfds_notice",
                "check_rule", "check_run", "check_result", "link_proposal", "item_link", "app_setting");
        List<String> actual = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()", String.class);
        assertThat(actual).containsAll(expected);
    }

    /** V20261206_1900: 이미 적재한 판의 업체명 정리 값을 새 규칙(쉼표·붙임표 지움, 소문자)으로 고친다(I-19) */
    @Test
    void companyNormMigrationRewritesOldValues() throws Exception {
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, row_count) VALUES ('2089-01-31', 'fake.csv', 3)");
        long v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2089-01-31'", Long.class);
        String sql = "INSERT INTO std_code (version_id, std_code, product_name, company, company_norm, raw_line) VALUES (?, ?, '가짜약', ?, ?, '가짜 줄')";
        jdbc.update(sql, v, "8808900000011", "사노피-아벤티스코리아(주)", "사노피-아벤티스코리아");   // 앞 규칙으로 정리한 값
        jdbc.update(sql, v, "8808900000028", "Fake Pharma, Inc.", "FakePharma,Inc");
        jdbc.update(sql, v, "8808900000035", "-", "-");
        String migration = new String(new ClassPathResource("db/migration/V20261206_1900__company_norm_hyphen.sql")
                .getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        jdbc.update(String.join(" ", migration.lines().filter(l -> !l.startsWith("--")).toList()).replace(";", ""));
        assertThat(jdbc.queryForList("SELECT company_norm FROM std_code WHERE version_id = ? ORDER BY std_code", String.class, v))
                .containsExactly("사노피아벤티스코리아", "fakepharmainc", null);
    }

    @Test
    void checkRulesAreSeeded() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM check_rule", Integer.class)).isEqualTo(10);
        // CHK-012(참고)는 대시보드 문제 건수에서 빠지고, CHK-005는 그룹 수로 센다
        assertThat(jdbc.queryForList("SELECT rule_id FROM check_rule WHERE counts_in_dashboard = FALSE", String.class))
                .containsExactly("CHK-012");
        assertThat(jdbc.queryForList("SELECT rule_id FROM check_rule WHERE count_by_group = TRUE", String.class))
                .containsExactly("CHK-005");
    }

    @Test
    void stdCodeKeepsLeadingZerosAndComputesNineDigitCodes() {
        jdbc.update("INSERT INTO std_code_version (base_date, file_name) VALUES ('2099-01-31', 'test.csv')");
        Long versionId = jdbc.queryForObject(
                "SELECT version_id FROM std_code_version WHERE base_date = '2099-01-31'", Long.class);
        jdbc.update("""
                INSERT INTO std_code (version_id, std_code, rep_code, product_code, product_name, raw_line)
                VALUES (?, '8800123456789', '8800123400001', '012345678', '시험약', '원본 줄')
                """, versionId);

        var row = jdbc.queryForMap("SELECT std9, rep9, product_code FROM std_code WHERE version_id = ?", versionId);
        assertThat(row.get("std9")).isEqualTo("012345678");      // 13자리의 4~12번째 자리
        assertThat(row.get("rep9")).isEqualTo("012340000");
        assertThat(row.get("product_code")).isEqualTo("012345678"); // 앞자리 0 보존(MDC-029)

        // 같은 기준일 판은 두 번 넣을 수 없다(MDC-003)
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO std_code_version (base_date, file_name) VALUES ('2099-01-31', 'again.csv')"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void proposerCannotApproveOwnProposalEvenInDb() {
        jdbc.update("INSERT INTO app_user (login_id, display_name, password_hash, role) VALUES ('schema_t1', '시험1', 'x', 'STAFF')");
        jdbc.update("INSERT INTO app_user (login_id, display_name, password_hash, role) VALUES ('schema_t2', '시험2', 'x', 'APPROVER')");
        Long staff = jdbc.queryForObject("SELECT user_id FROM app_user WHERE login_id = 'schema_t1'", Long.class);
        Long approver = jdbc.queryForObject("SELECT user_id FROM app_user WHERE login_id = 'schema_t2'", Long.class);

        jdbc.update("""
                INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name)
                VALUES ('T-0001', '2099-01-02', 'REGULAR', 'REGULAR', 2099, 'test.xlsx')
                """);
        Long noticeId = jdbc.queryForObject("SELECT notice_id FROM bid_notice WHERE notice_no = 'T-0001'", Long.class);
        jdbc.update("INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, is_demo) VALUES ('T0001', ?, '012345678', TRUE)",
                noticeId);
        Long itemId = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = 'T0001'", Long.class);

        jdbc.update("INSERT INTO link_proposal (item_id, new_ins_code, reason, proposed_by) VALUES (?, '087654321', '시험 근거', ?)",
                itemId, staff);
        Long proposalId = jdbc.queryForObject("SELECT MAX(proposal_id) FROM link_proposal WHERE item_id = ?", Long.class, itemId);

        // 제안자 = 결재자는 DB가 거절(MDC-002), 다른 사람은 승인 가능
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE link_proposal SET status = 'APPROVED', decided_by = ?, decided_at = NOW() WHERE proposal_id = ?",
                staff, proposalId))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_link_proposal_two_person");
        jdbc.update("UPDATE link_proposal SET status = 'APPROVED', decided_by = ?, decided_at = NOW() WHERE proposal_id = ?",
                approver, proposalId);

        // 정해진 값 밖의 상태·연결 방식은 거절
        assertThatThrownBy(() -> jdbc.update("UPDATE link_proposal SET status = 'DONE' WHERE proposal_id = ?", proposalId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO item_link (item_id, version_id, link_method) VALUES (?, 1, 'GUESS')", itemId))
                .isInstanceOf(DataAccessException.class);
    }

    /** 감사 이력 행위·시각 색인(이력 화면 거르기·마지막 수집 시각 조회용) */
    @Test
    void auditLogHasActionTimeIndex() {
        List<String> cols = jdbc.queryForList("""
                SELECT column_name FROM information_schema.statistics
                 WHERE table_schema = DATABASE() AND table_name = 'audit_log' AND index_name = 'ix_audit_action_time'
                 ORDER BY seq_in_index""", String.class);
        org.assertj.core.api.Assertions.assertThat(cols).containsExactly("action", "occurred_at");
    }

    @Autowired
    org.springframework.core.env.Environment env;

    /** 공용 업무 PC: 자리를 비우면 30분 뒤 다시 로그인 */
    @Test
    void sessionTimesOutAfterThirtyMinutes() {
        org.assertj.core.api.Assertions.assertThat(env.getProperty("server.servlet.session.timeout")).isEqualTo("30m");
    }
}
