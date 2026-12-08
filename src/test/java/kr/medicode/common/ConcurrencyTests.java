package kr.medicode.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.ModelAndView;

/** 동시 수정 충돌을 알아보고 다시 하는 부품과, 공통 오류 응답(12-08 견고성 QA). DB 없이 본다 */
class ConcurrencyTests {

    /** MariaDB 11.8 스냅샷 격리가 내는 1020 이 MyBatis·Spring 을 거쳐 오는 모양 그대로 */
    static UncategorizedSQLException changedSinceRead() {
        return new UncategorizedSQLException("update", "UPDATE x",
                new SQLException("Record has changed since last read in table 'link_proposal'", "HY000", 1020));
    }

    @Test
    void knowsClashesByErrorCode() {
        assertThat(Concurrency.clash(changedSinceRead())).isTrue();
        assertThat(Concurrency.clash(new UncategorizedSQLException("u", "s", new SQLException("deadlock", "40001", 1213)))).isTrue();
        assertThat(Concurrency.clash(new DataIntegrityViolationException("too long",
                new SQLException("Data too long", "22001", 1406)))).isFalse();
        assertThat(Concurrency.updated(() -> { throw changedSinceRead(); })).isZero();   // 이미 남이 바꿈 = 0행
        assertThat(Concurrency.updated(() -> 1)).isEqualTo(1);
    }

    @Test
    void retriesOnlyClashesAndOnlyAFewTimes() {
        AtomicInteger calls = new AtomicInteger();
        assertThat(Concurrency.retry(() -> {
            if (calls.incrementAndGet() < 3) {
                throw changedSinceRead();
            }
            return "ok";
        })).isEqualTo("ok");
        assertThat(calls).hasValue(3);

        calls.set(0);
        assertThatThrownBy(() -> Concurrency.retry(() -> {
            calls.incrementAndGet();
            throw changedSinceRead();
        })).isInstanceOf(UncategorizedSQLException.class);
        assertThat(calls).hasValue(Concurrency.ATTEMPTS);

        calls.set(0);
        assertThatThrownBy(() -> Concurrency.retry(() -> {
            calls.incrementAndGet();
            throw new IllegalStateException("다른 오류");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(calls).hasValue(1);                                   // 충돌이 아니면 다시 하지 않는다
    }

    @Test
    void answersInWordsForApiAndScreens() {
        ErrorAdvice advice = new ErrorAdvice(new MockEnvironment().withProperty("spring.servlet.multipart.max-file-size", "100MB"));

        Object api = advice.clash(changedSinceRead(), new MockHttpServletRequest("POST", "/api/checks/run"));
        assertThat(api).isInstanceOf(ResponseEntity.class);
        assertThat(((ResponseEntity<?>) api).getStatusCode().value()).isEqualTo(409);
        assertThat(((ResponseEntity<?>) api).getBody()).isEqualTo(Map.of("message", ErrorAdvice.CLASH));

        Object page = advice.clash(changedSinceRead(), new MockHttpServletRequest("POST", "/checks/run"));
        assertThat(page).isInstanceOf(ModelAndView.class);
        assertThat(((ModelAndView) page).getModel()).containsEntry("message", ErrorAdvice.CLASH).containsEntry("status", 409);

        DataIntegrityViolationException other = new DataIntegrityViolationException("x");
        assertThatThrownBy(() -> advice.clash(other, new MockHttpServletRequest("POST", "/api/x"))).isSameAs(other);

        Object big = advice.tooLarge(new MaxUploadSizeExceededException(100L * 1024 * 1024),
                new MockHttpServletRequest("POST", "/api/bids"));
        assertThat(((ResponseEntity<?>) big).getStatusCode().value()).isEqualTo(413);
        assertThat(((ResponseEntity<?>) big).getBody().toString()).contains("100MB까지");
    }
}
