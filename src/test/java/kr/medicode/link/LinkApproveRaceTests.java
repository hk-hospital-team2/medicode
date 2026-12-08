package kr.medicode.link;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import kr.medicode.MedicodeTest;

/**
 * 승인이 지금 연결을 바꾸는 도중에 자동 연결이 돌면, 자동 연결은 승인 전 모습을 읽고 같은 품목에 지금 연결을 또 넣으려다
 * uk_item_link_current 에 걸려 500 + 전체 롤백이 났다. 이제 app_lock 으로 차례로 돌아 자동 연결이 승인 결과를 보고 지나간다.
 * 두 트랜잭션이 실제로 겹쳐야 해서 클래스 트랜잭션 없이 돌린다. 자동 연결은 끝에 되돌리고, 승인 흉내로 넣은 행은 지운다.
 */
@MedicodeTest
class LinkApproveRaceTests {

    static final String NO = "TRACE1";
    static final String HOSP = "TRACE-A";

    @Autowired
    LinkAutoService link;

    @Autowired
    LinkMapper mapper;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager tm;

    /** 시험 전 현재 판(없으면 null). 끝나면 되돌린다 */
    Long before;

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM item_link WHERE item_id IN (SELECT item_id FROM hospital_item WHERE hosp_code = ?)", HOSP);
        jdbc.update("DELETE FROM hospital_item WHERE hosp_code = ?", HOSP);
        jdbc.update("DELETE FROM bid_notice WHERE notice_no = ?", NO);
        jdbc.update("DELETE FROM std_code_version WHERE file_name = 'race.csv'");
        if (before != null) {
            jdbc.update("UPDATE std_code_version SET is_current = TRUE WHERE version_id = ?", before);
        }
    }

    @Test
    void autoLinkWaitsForApprovalInsteadOfFailing() throws Exception {
        jdbc.update("""
                INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name)
                VALUES (?, '2093-01-01', 'REGULAR', 'REGULAR', 2093, '가짜.xlsx')""", NO);
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, ingredient, spec, is_demo)
                VALUES (?, (SELECT notice_id FROM bid_notice WHERE notice_no = ?), NULL, 'Fake 1mg', '1T', TRUE)""", HOSP, NO);
        long item = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = ?", Long.class, HOSP);
        before = jdbc.queryForList("SELECT version_id FROM std_code_version WHERE is_current = TRUE", Long.class)
                .stream().findFirst().orElse(null);
        jdbc.update("UPDATE std_code_version SET is_current = FALSE");
        jdbc.update("INSERT INTO std_code_version (base_date, file_name, is_current) VALUES ('2093-01-31', 'race.csv', TRUE)");
        long vid = jdbc.queryForObject("SELECT version_id FROM std_code_version WHERE file_name = 'race.csv'", Long.class);

        CountDownLatch locked = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // 승인 흉내: 잠금을 잡고 지금 연결을 넣은 채 잠시 머문 뒤 커밋
            Future<?> approve = pool.submit(() -> new TransactionTemplate(tm).executeWithoutResult(s -> {
                mapper.lockLinks();
                jdbc.update("INSERT INTO item_link (item_id, version_id, ins_code, link_method) VALUES (?, ?, NULL, 'NONE')",
                        item, vid);
                locked.countDown();
                sleep(1500);
            }));
            assertThat(locked.await(30, TimeUnit.SECONDS)).isTrue();
            // 그사이 자동 연결: 잠금 없으면 여기서 DuplicateKeyException. 다른 품목은 건드리지 않게 되돌린다
            Future<?> auto = pool.submit(() -> new TransactionTemplate(tm).executeWithoutResult(s -> {
                link.run(null);
                s.setRollbackOnly();
            }));
            approve.get(30, TimeUnit.SECONDS);
            auto.get(60, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM item_link WHERE item_id = ? AND is_current = TRUE",
                Integer.class, item)).isEqualTo(1);
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
