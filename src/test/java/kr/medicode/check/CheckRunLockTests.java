package kr.medicode.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import kr.medicode.MedicodeTest;

/**
 * 점검 실행이 겹치면 uk_check_result 충돌(500)이 났다. 이제 app_lock('check_run')을 먼저 잡아 차례로 돈다.
 * 다른 쪽이 잠금 행만 잡고 있어도 run 이 기다리는지 본다. 두 트랜잭션 모두 되돌려 공유 DB를 건드리지 않는다.
 */
@MedicodeTest
class CheckRunLockTests {

    @Autowired
    CheckService check;

    @Autowired
    CheckMapper mapper;

    @Autowired
    PlatformTransactionManager tm;

    @Test
    void runWaitsForOtherRun() throws Exception {
        CountDownLatch locked = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> holder = pool.submit(() -> new TransactionTemplate(tm).executeWithoutResult(s -> {
                mapper.lockChecks();
                locked.countDown();
                sleep(1500);
                s.setRollbackOnly();
            }));
            assertThat(locked.await(30, TimeUnit.SECONDS)).isTrue();
            Future<Long> run = pool.submit(() -> {
                long start = System.nanoTime();
                new TransactionTemplate(tm).executeWithoutResult(s -> {
                    s.setRollbackOnly();
                    try {
                        check.run("MANUAL", null);
                    } catch (CheckException e) {
                        // 현재 판이 없어도 잠금은 먼저 잡으므로 기다린 뒤 여기로 온다
                    }
                });
                return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            });
            holder.get(30, TimeUnit.SECONDS);
            assertThat(run.get(60, TimeUnit.SECONDS)).as("run 이 잠금을 기다린 시간(ms)").isGreaterThanOrEqualTo(1000);
        } finally {
            pool.shutdownNow();
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
