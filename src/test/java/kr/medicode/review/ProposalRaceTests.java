package kr.medicode.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;

import kr.medicode.MedicodeTest;

/**
 * 여러 사람이 같은 순간에 누를 때(12-08 동시성 QA). 실제로 커밋해야 부딪히므로 @Transactional 을 붙이지 않고,
 * 지어낸 품목 하나(RACE01)만 만들고 끝나면 지운다. 감사 이력은 추가만 하므로 남는다.
 * <ul>
 *   <li>같은 품목에 동시에 제안 → 하나만 받고 나머지는 409(전에는 대기 제안이 여러 개 생겼다)</li>
 *   <li>같은 제안을 동시에 반려 → 하나만 되고 나머지는 409(전에는 DB 1020 오류가 500 으로 나갔다)</li>
 * </ul>
 */
@MedicodeTest
class ProposalRaceTests {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ProposalService service;

    long itemId;

    @BeforeEach
    void item() {
        jdbc.update("INSERT INTO bid_notice (notice_no, posted_date, kind, form_type, bid_year, file_name) "
                + "VALUES ('T-RACE', '2093-04-21', 'REGULAR', 'REGULAR', 2093, 'race.xlsx')");
        jdbc.update("""
                INSERT INTO hospital_item (hosp_code, first_notice_id, ins_code, ingredient, spec, is_demo)
                VALUES ('RACE01', (SELECT notice_id FROM bid_notice WHERE notice_no = 'T-RACE'), '990000001',
                        'Race ingredient 1mg', '1mg/tab', TRUE)""");
        itemId = jdbc.queryForObject("SELECT item_id FROM hospital_item WHERE hosp_code = 'RACE01'", Long.class);
    }

    @AfterEach
    void clear() {
        jdbc.update("DELETE FROM link_proposal WHERE item_id = ?", itemId);
        jdbc.update("DELETE FROM hospital_item WHERE item_id = ?", itemId);
        jdbc.update("DELETE FROM bid_notice WHERE notice_no = 'T-RACE'");
    }

    @Test
    void onlyOneProposalPerItemEvenWhenSentTogether() throws Exception {
        List<HttpStatus> got = together(4, i -> {
            ProposalTests.as(i % 2 == 0 ? "staff1" : "admin1", i % 2 == 0 ? "STAFF" : "ADMIN");
            service.create(itemId, "990000002", "동시 제안 시험 " + i, null);
            return HttpStatus.CREATED;
        });
        assertThat(got).containsOnlyOnce(HttpStatus.CREATED).filteredOn(s -> s != HttpStatus.CREATED)
                .containsOnly(HttpStatus.CONFLICT);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM link_proposal WHERE item_id = ? AND status = 'PENDING'",
                Integer.class, itemId)).isEqualTo(1);
    }

    @Test
    void secondDecisionAtTheSameMomentIsConflictNotServerError() throws Exception {
        ProposalTests.as("staff1", "STAFF");
        long id = service.create(itemId, "990000002", "동시 반려 시험", null);
        SecurityContextHolder.clearContext();

        List<HttpStatus> got = together(2, i -> {
            ProposalTests.as(i == 0 ? "approver1" : "admin1", i == 0 ? "APPROVER" : "ADMIN");
            service.reject(id, "동시 반려 " + i);
            return HttpStatus.OK;
        });
        assertThat(got).containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.CONFLICT);
        assertThat(jdbc.queryForObject("SELECT status FROM link_proposal WHERE proposal_id = ?", String.class, id))
                .isEqualTo("REJECTED");
    }

    interface Job {
        HttpStatus run(int i) throws Exception;
    }

    /** n 개 스레드가 장벽에서 함께 출발한다. ProposalException 은 그 상태로, 그 밖의 예외는 500 으로 센다 */
    static List<HttpStatus> together(int n, Job job) throws Exception {
        CyclicBarrier start = new CyclicBarrier(n);
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            List<Future<HttpStatus>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int k = i;
                Callable<HttpStatus> c = () -> {
                    try {
                        start.await();
                        return job.run(k);
                    } catch (ProposalException e) {
                        return e.status();
                    } catch (RuntimeException e) {
                        return HttpStatus.INTERNAL_SERVER_ERROR;
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                };
                futures.add(pool.submit(c));
            }
            List<HttpStatus> out = new ArrayList<>();
            for (Future<HttpStatus> f : futures) {
                out.add(f.get());
            }
            return out;
        } finally {
            pool.shutdownNow();
        }
    }
}
