package kr.medicode.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import kr.medicode.MedicodeTest;

/**
 * [올리기] 두 번 누르기: 같은 공고를 거의 동시에 두 번 올리면 '이미 있나' 확인을 둘 다 통과하고, 늦은 쪽이 UNIQUE 에 걸려
 * 500 이 났다. 이제 하나는 201, 나머지는 같은 409. 두 요청이 실제로 겹쳐야 해서 트랜잭션 없이 돌리고 끝나면 지운다.
 */
@MedicodeTest
class BidDoubleSubmitTests {

    static final String NO = "99871";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM bid_item WHERE notice_id IN (SELECT notice_id FROM bid_notice WHERE notice_no = ?)", NO);
        jdbc.update("DELETE FROM bid_notice WHERE notice_no = ?", NO);
    }

    @Test
    void sameNoticeTwiceAtOnceGivesConflictNotServerError() throws Exception {
        byte[] file = BidTests.mainFile();
        int n = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Callable<Integer> call = () -> {
                    start.await();
                    return mvc.perform(multipart("/api/bids")
                                    .file(new MockMultipartFile("file", "main.xlsx", "application/octet-stream", file))
                                    .param("noticeNo", NO).param("postedDate", "2091-05-01").param("kind", "REGULAR")
                                    .with(user("staff1").roles("STAFF")).with(csrf()))
                            .andReturn().getResponse().getStatus();
                };
                results.add(pool.submit(call));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : results) {
                statuses.add(f.get());
            }
            assertThat(statuses).containsOnly(201, 409);
            assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bid_notice WHERE notice_no = ?", Integer.class, NO)).isEqualTo(1);
    }
}
