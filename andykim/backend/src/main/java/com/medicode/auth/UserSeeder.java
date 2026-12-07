package com.medicode.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** 처음 실행 때 시연 계정 3개를 만든다 (계정은 관리자가 발급, 회원가입 화면 없음). */
@Component
public class UserSeeder implements ApplicationRunner {

    private final UserMapper users;
    private final PasswordEncoder encoder;
    private final String seedPassword;

    public UserSeeder(UserMapper users, PasswordEncoder encoder,
                      @Value("${medicode.seed.password}") String seedPassword) {
        this.users = users;
        this.encoder = encoder;
        this.seedPassword = seedPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        add("master", "김담당", "MASTER", "담당자(약무정보)");
        add("approver", "이승인", "APPROVER", "승인자(약제부 책임)");
        add("admin", "박관리", "ADMIN", "관리자(전산팀)");
    }

    private void add(String id, String name, String role, String label) {
        AppUser u = new AppUser();
        u.loginId = id;
        u.passwordHash = encoder.encode(seedPassword);
        u.name = name;
        u.role = role;
        u.roleLabel = label;
        users.insert(u);
    }
}
