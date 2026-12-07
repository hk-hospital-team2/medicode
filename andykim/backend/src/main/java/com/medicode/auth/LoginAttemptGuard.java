package com.medicode.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 같은 아이디로 정해진 횟수 이상 로그인에 실패하면 일정 시간 막는다 (MDC-001). */
@Component
public class LoginAttemptGuard {

    private final int maxFailures;
    private final Duration lockTime;
    private final Map<String, State> states = new ConcurrentHashMap<>();

    public LoginAttemptGuard(@Value("${medicode.login-limit.max-failures:5}") int maxFailures,
                             @Value("${medicode.login-limit.lock-minutes:10}") int lockMinutes) {
        this.maxFailures = maxFailures;
        this.lockTime = Duration.ofMinutes(lockMinutes);
    }

    public boolean isLocked(String loginId) {
        State s = states.get(key(loginId));
        return s != null && s.lockedUntil != null && Instant.now().isBefore(s.lockedUntil);
    }

    /** 남은 잠금 시간(분, 올림). 잠겨 있지 않으면 0. */
    public long remainingMinutes(String loginId) {
        State s = states.get(key(loginId));
        if (s == null || s.lockedUntil == null) {
            return 0;
        }
        long sec = Duration.between(Instant.now(), s.lockedUntil).getSeconds();
        return sec <= 0 ? 0 : (sec + 59) / 60;
    }

    public void failed(String loginId) {
        State s = states.computeIfAbsent(key(loginId), k -> new State());
        synchronized (s) {
            if (s.lockedUntil != null && Instant.now().isAfter(s.lockedUntil)) {
                s.failures = 0;
                s.lockedUntil = null;
            }
            s.failures++;
            if (s.failures >= maxFailures) {
                s.lockedUntil = Instant.now().plus(lockTime);
            }
        }
    }

    public void succeeded(String loginId) {
        states.remove(key(loginId));
    }

    private static String key(String loginId) {
        return loginId == null ? "" : loginId.trim().toLowerCase();
    }

    private static final class State {
        int failures;
        Instant lockedUntil;
    }
}
