package kr.medicode.common;

import java.sql.SQLException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;

/**
 * 두 사람이 같은 행을 동시에 고칠 때 DB가 내는 오류를 알아본다(12-08 동시성 QA).
 * MariaDB 11.8 은 기본으로 스냅샷 격리를 켜 둬서(innodb_snapshot_isolation), 내가 읽은 뒤 남이 바꾼 행을
 * 고치려 하면 1020(Record has changed since last read)을 낸다. 교착 1213, 잠금 대기 초과 1205 도 같은 경우로 본다.
 */
public final class Concurrency {

    /** 다시 해 보는 횟수(처음 포함) */
    static final int ATTEMPTS = 3;

    private static final Logger log = LoggerFactory.getLogger(Concurrency.class);

    private Concurrency() {
    }

    /** 이런 오류면 true */
    public static boolean clash(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConcurrencyFailureException) {
                return true;
            }
            if (t instanceof SQLException s && (s.getErrorCode() == 1020 || s.getErrorCode() == 1213 || s.getErrorCode() == 1205)) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    /** 조건 붙은 UPDATE 를 실행하고, 남과 부딪혔으면 0행(이미 바뀜)으로 본다 */
    public static int updated(IntSupplier update) {
        try {
            return update.getAsInt();
        } catch (DataAccessException e) {
            if (clash(e)) {
                return 0;
            }
            throw e;
        }
    }

    /**
     * 트랜잭션 하나를 통째로 다시 해 본다. 재점검처럼 결과 전체를 고치는 일이 동시에 돌면 늦은 쪽이 부딪히는데,
     * 앞 사람이 끝난 뒤 새로 읽고 다시 하면 맞는 결과가 나온다. 트랜잭션 밖(Controller·이벤트)에서만 부른다.
     */
    public static <T> T retry(Supplier<T> work) {
        for (int attempt = 1; ; attempt++) {
            try {
                return work.get();
            } catch (RuntimeException e) {
                if (attempt >= ATTEMPTS || !clash(e)) {
                    throw e;
                }
                log.info("동시 수정과 부딪혀 다시 합니다({}/{}): {}", attempt + 1, ATTEMPTS, e.getClass().getSimpleName());
                try {
                    Thread.sleep(100L * attempt + ThreadLocalRandom.current().nextLong(100));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }
}
