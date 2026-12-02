package kr.medicode.common;

import java.time.LocalDateTime;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import kr.medicode.audit.AuditService;
import kr.medicode.user.UserMapper;

/**
 * 로그인·권한(MDC-001, MDC-002). 서버 세션, BCrypt, CSRF 방어 기본 켜짐.
 * 5번 연속 실패하면 10분 잠금(팀 확정 전 기본값).
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    static final int MAX_FAILURES = 5;
    static final int LOCK_MINUTES = 10;

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationSuccessHandler onSuccess,
                                            AuthenticationFailureHandler onFailure) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/css/**", "/js/**", "/error").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .formLogin(form -> form
                .loginPage("/login")
                .successHandler(onSuccess)
                .failureHandler(onFailure)
                .permitAll())
            .logout(l -> l.logoutSuccessUrl("/login?logout").permitAll())
            .sessionManagement(s -> s.sessionFixation(f -> f.changeSessionId()));
        return http.build();
    }

    @Bean
    AuthenticationSuccessHandler onSuccess(UserMapper users, AuditService audit) {
        return (request, response, authentication) -> {
            users.resetFailures(authentication.getName());
            audit.record("LOGIN", "USER", authentication.getName(), null);
            response.sendRedirect(request.getContextPath() + "/");
        };
    }

    @Bean
    AuthenticationFailureHandler onFailure(UserMapper users, AuditService audit) {
        return (request, response, exception) -> {
            String loginId = request.getParameter("username");
            String reason = "bad";
            if (exception instanceof LockedException) {
                reason = "locked";
            } else if (loginId != null) {
                users.findByLoginId(loginId).ifPresent(u -> {
                    LocalDateTime lockUntil = u.failedCount() + 1 >= MAX_FAILURES
                            ? LocalDateTime.now().plusMinutes(LOCK_MINUTES) : null;
                    users.recordFailure(loginId, lockUntil);
                });
            }
            audit.recordAs(loginId, "LOGIN_FAIL", reason, request.getRemoteAddr());
            response.sendRedirect(request.getContextPath() + "/login?error=" + reason);
        };
    }
}
