package kr.medicode.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import kr.medicode.MedicodeTest;

/** 감사 이력은 추가만 되고, 수정·삭제는 DB가 막는다(MDC-022). */
@MedicodeTest
class AuditLogProtectionTests {

    @Autowired
    AuditService auditService;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void insertWorksButUpdateAndDeleteAreBlocked() {
        auditService.recordAs("tester", "TEST_EVENT", "보호 시험", "127.0.0.1");
        Long id = jdbc.queryForObject(
                "SELECT MAX(audit_id) FROM audit_log WHERE action = 'TEST_EVENT'", Long.class);
        assertThat(id).isNotNull();

        assertThatThrownBy(() -> jdbc.update("UPDATE audit_log SET detail = '변조' WHERE audit_id = ?", id))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("audit_log");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_log WHERE audit_id = ?", id))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("audit_log");

        assertThat(jdbc.queryForObject("SELECT detail FROM audit_log WHERE audit_id = ?", String.class, id))
                .isEqualTo("보호 시험");
    }
}
