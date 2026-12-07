package com.medicode.auth;

import com.medicode.audit.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.util.HtmlUtils;

/**
 * 세션 로그인 · 역할 · CSRF (Thymeleaf 폼에 CSRF 토큰이 자동으로 들어간다).
 * 로그인·로그아웃·로그인 실패와 권한 없는 요청(403)은 감사 이력에 남긴다 (MDC-001·002·022).
 */
@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(UserMapper users, LoginAttemptGuard guard) {
        return loginId -> {
            AppUser u = users.findByLoginId(loginId);
            if (u == null) {
                throw new UsernameNotFoundException("계정 없음");
            }
            return User.withUsername(u.loginId)
                    .password(u.passwordHash)
                    .roles(u.role)
                    .accountLocked(guard.isLocked(loginId))
                    .build();
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, LoginAttemptGuard guard, AuditService audit,
                                                   UserMapper users) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/css/**", "/js/**", "/favicon.ico", "/error").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .exceptionHandling(ex -> ex.accessDeniedHandler((req, res, denied) -> denied(req, res, denied, audit, users)))
            .formLogin(form -> form
                .loginPage("/login")
                .usernameParameter("loginId")
                .passwordParameter("password")
                .successHandler((req, res, auth) -> {
                    guard.succeeded(auth.getName());
                    audit.log(users.findByLoginId(auth.getName()), "로그인", auth.getName(), "");
                    res.sendRedirect(req.getContextPath() + "/work");
                })
                .failureHandler((req, res, ex) -> {
                    String id = req.getParameter("loginId");
                    String msg;
                    if (ex instanceof LockedException) {
                        msg = "로그인 실패가 반복되어 잠겼습니다. " + guard.remainingMinutes(id) + "분 뒤에 다시 시도하세요.";
                    } else {
                        guard.failed(id);
                        msg = guard.isLocked(id)
                            ? "로그인 실패가 반복되어 " + guard.remainingMinutes(id) + "분 동안 잠겼습니다."
                            : "아이디 또는 비밀번호가 맞지 않습니다.";
                    }
                    audit.logAs(id == null ? "-" : id, "미인증", "로그인 실패", id, msg);
                    req.getSession().setAttribute("loginError", msg);
                    res.sendRedirect(req.getContextPath() + "/login?error");
                })
                .permitAll())
            .logout(logout -> logout
                .logoutUrl("/logout")
                .addLogoutHandler((req, res, auth) -> {
                    if (auth != null) {
                        audit.log(users.findByLoginId(auth.getName()), "로그아웃", auth.getName(), "");
                    }
                })
                .logoutSuccessUrl("/login?logout")
                .permitAll());
        return http.build();
    }

    /** 403: 감사 이력에 남기고 이유를 보여 준다. */
    private static void denied(HttpServletRequest req, HttpServletResponse res, AccessDeniedException e, AuditService audit,
                               UserMapper users) throws IOException {
        String who = req.getUserPrincipal() == null ? null : req.getUserPrincipal().getName();
        AppUser u = who == null ? null : users.findByLoginId(who);
        String reason = e.getMessage() == null || e.getMessage().startsWith("Access Denied") ? "권한이 없는 요청입니다." : e.getMessage();
        if (u != null) {
            audit.log(u, "권한 없음(403)", req.getMethod() + " " + req.getRequestURI(), reason);
        } else {
            audit.logAs(who == null ? "-" : who, "미인증", "권한 없음(403)", req.getMethod() + " " + req.getRequestURI(), reason);
        }
        res.setStatus(HttpServletResponse.SC_FORBIDDEN);
        res.setContentType("text/html; charset=UTF-8");
        res.getWriter().write("<!DOCTYPE html><html lang=\"ko\"><head><meta charset=\"UTF-8\"><title>권한 없음 · MediCode</title>"
            + "<link rel=\"stylesheet\" href=\"/css/app.css\"></head><body><div class=\"login-wrap\"><div class=\"login\">"
            + "<h1><b>MC</b> 권한 없음 (403)</h1><p class=\"note\">" + HtmlUtils.htmlEscape(reason, "UTF-8")
            + "</p><p class=\"note\">이 요청은 감사 이력에 기록되었습니다.</p><a class=\"btn p\" href=\"javascript:history.back()\">돌아가기</a>"
            + " <a class=\"btn\" href=\"/work\">점검 작업</a></div></div></body></html>");
    }
}
