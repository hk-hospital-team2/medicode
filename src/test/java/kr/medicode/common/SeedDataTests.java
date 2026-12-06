package kr.medicode.common;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.annotation.Transactional;

import kr.medicode.MedicodeTest;
import kr.medicode.check.CheckRunResult;
import kr.medicode.check.CheckService;
import kr.medicode.link.LinkAutoService;
import kr.medicode.link.LinkRunResult;

/**
 * 발판 데이터(db/seed/R__local_demo_flow.sql, WBS 4.1)가 local 에서 흐름 한 번(판 → 자동 연결 → 점검)을 보여 주는지 확인한다.
 * 시험·CI에는 seed 가 안 들어가므로 이 시험이 파일을 직접 돌린다. 두 번 돌려도 같아야 한다(R__ 는 바뀔 때마다 다시 돈다).
 */
@MedicodeTest
@Transactional
class SeedDataTests {

    @Autowired
    DataSource dataSource;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LinkAutoService link;

    @Autowired
    CheckService check;

    void seed() {
        DatabasePopulatorUtils.execute(
                new ResourceDatabasePopulator(new ClassPathResource("db/seed/R__local_demo_flow.sql")), dataSource);
    }

    @Test
    void demoSeedShowsEveryLinkStepAndCheckRuleAndCanRunTwice() {
        seed();
        seed();
        long v = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE base_date = '2023-08-31'", Long.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM std_code WHERE version_id = ?", Integer.class, v)).isEqualTo(19);
        assertThat(jdbc.queryForObject("SELECT row_count FROM std_code_version WHERE version_id = ?", Integer.class, v))
                .isEqualTo(19);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM hospital_item WHERE hosp_code LIKE 'DEMO%' AND is_demo = TRUE",
                Integer.class)).isEqualTo(20);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bid_item WHERE hosp_code LIKE 'DEMO%'", Integer.class))
                .isEqualTo(20);

        LinkRunResult l = link.run(v);
        assertThat(l.total()).isEqualTo(20);
        assertThat(l.product()).isEqualTo(15);
        assertThat(l.rep()).isEqualTo(1);
        assertThat(l.packOk()).isEqualTo(1);
        assertThat(l.packMismatch()).isEqualTo(1);
        assertThat(l.packUncomparable()).isZero();
        assertThat(l.none()).isEqualTo(2);

        CheckRunResult c = check.run("MANUAL", v);
        assertThat(c.byRule()).containsEntry("CHK-001", 1).containsEntry("CHK-002", 1).containsEntry("CHK-003", 2)
                .containsEntry("CHK-004", 3).containsEntry("CHK-005", 2);
        assertThat(c.chk005Groups()).isEqualTo(1);
        assertThat(c.byFlag()).containsEntry("CHK-003 URGENT", 1).containsEntry("CHK-003 AFTER", 1)
                .containsEntry("CHK-004 URGENT", 1).containsEntry("CHK-004 SWITCHING", 1).containsEntry("CHK-004 AFTER", 1);
        assertThat(c.successorBasis()).containsEntry("PRODUCT", 1).containsEntry("BID", 1).containsEntry("CHECK", 1);
        assertThat(jdbc.queryForList("""
                SELECT h.hosp_code FROM check_result c JOIN hospital_item h ON h.item_id = c.item_id
                 WHERE c.rule_id = 'CHK-004' ORDER BY c.priority_flag""", String.class))
                .containsExactly("DEMO18", "DEMO17", "DEMO16");          // AFTER, SWITCHING, URGENT
    }
}
