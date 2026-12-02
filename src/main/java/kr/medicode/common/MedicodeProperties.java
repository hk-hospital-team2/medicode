package kr.medicode.common;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml 의 medicode.* 설정.
 * 시연 계정 비밀번호는 .env 의 DEMO_PASSWORD(저장소 제외)에서 온다.
 */
@ConfigurationProperties(prefix = "medicode")
public record MedicodeProperties(
        String dataDir,
        String hospitalLabel,
        List<DemoUser> demoUsers) {

    public MedicodeProperties {
        demoUsers = demoUsers == null ? List.of() : List.copyOf(demoUsers);
    }

    public record DemoUser(String loginId, String displayName, String role, String initialPassword) {
    }
}
