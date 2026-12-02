package kr.medicode;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** 앱이 시험용 DB로 뜨고, 마이그레이션이 모두 적용되는지 본다. */
@MedicodeTest
class MedicodeApplicationTests {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void contextLoadsAndMigrationsApplied() {
        Integer failed = jdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0", Integer.class);
        assertThat(failed).isZero();

        Integer batchTables = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() AND table_name = 'BATCH_JOB_INSTANCE'", Integer.class);
        assertThat(batchTables).isEqualTo(1);
    }

    @Test
    void demoUsersCreated() {
        assertThat(jdbc.queryForList("SELECT login_id FROM app_user ORDER BY login_id", String.class))
                .containsExactly("admin1", "approver1", "staff1");
    }
}
