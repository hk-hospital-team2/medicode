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
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import kr.medicode.audit.AuditService;
import kr.medicode.user.SettingService;
import kr.medicode.user.UserMapper;

/**
 * 로그인·권한(MDC-001, MDC-002). 서버 세션, BCrypt, CSRF 방어 기본 켜짐.
 * 연속 실패 횟수·잠금 시간은 설정 화면 값(기본 5회·10분, SettingService)을 쓴다. 로그인한 사람이 권한 없는 주소에 오면 감사 이력에 '권한 거부'로 남긴다(MDC-022).
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationSuccessHandler onSuccess,
                                            AuthenticationFailureHandler onFailure, AccessDeniedHandler onDenied)
            throws Exception {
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
            .exceptionHandling(e -> e.accessDeniedHandler(onDenied))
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

    /** 권한 거부: 주소와 방식을 감사 이력에 남기고 평소처럼 403을 돌려준다 */
    @Bean
    AccessDeniedHandler onDenied(AuditService audit) {
        AccessDeniedHandlerImpl fallback = new AccessDeniedHandlerImpl();
        return (request, response, exception) -> {
            String path = request.getRequestURI().substring(request.getContextPath().length());
            audit.record("ACCESS_DENIED", "URL", path.length() > 100 ? path.substring(0, 100) : path,
                    request.getMethod() + " " + path);
            fallback.handle(request, response, exception);
        };
    }

    @Bean
    AuthenticationFailureHandler onFailure(UserMapper users, AuditService audit, SettingService settings) {
        return (request, response, exception) -> {
            String loginId = request.getParameter("username");
            String reason = "bad";
            if (exception instanceof LockedException) {
                reason = "locked";
            } else if (loginId != null) {
                users.findByLoginId(loginId).ifPresent(u -> {
                    LocalDateTime lockUntil = u.failedCount() + 1 >= settings.maxFailures()
                            ? LocalDateTime.now().plusMinutes(settings.lockMinutes()) : null;
                    users.recordFailure(loginId, lockUntil);
                });
            }
            audit.recordAs(loginId, "LOGIN_FAIL", reason, request.getRemoteAddr());
            // 잠겼으면(이번 실패로 잠긴 경우 포함) 남은 시간을 분 단위로 올림해 안내한다(MDC-001 ③)
            LocalDateTime until = loginId == null ? null
                    : users.findByLoginId(loginId).map(u -> u.lockedUntil()).orElse(null);
            LocalDateTime now = LocalDateTime.now();
            String target = "/login?error=" + reason;
            if (until != null && until.isAfter(now)) {
                long minutes = Math.max(1, (java.time.Duration.between(now, until).getSeconds() + 59) / 60);
                target = "/login?error=locked&min=" + minutes;
            }
            response.sendRedirect(request.getContextPath() + target);
        };
    }
}
