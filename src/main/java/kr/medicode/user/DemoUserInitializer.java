package kr.medicode.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import kr.medicode.common.MedicodeProperties;

/**
 * 시연 계정을 만든다(이미 있으면 건너뜀). 회원가입 화면은 두지 않는다(MDC-001 ④).
 * 비밀번호가 비어 있으면 계정을 만들지 않고 경고만 남긴다.
 */
@Component
public class DemoUserInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoUserInitializer.class);

    private final MedicodeProperties properties;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public DemoUserInitializer(MedicodeProperties properties, UserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (MedicodeProperties.DemoUser u : properties.demoUsers()) {
            if (u.initialPassword() == null || u.initialPassword().isBlank()) {
                log.warn("시연 계정 {}의 비밀번호가 비어 있어 만들지 않습니다(.env 의 DEMO_PASSWORD 확인).", u.loginId());
                continue;
            }
            if (userMapper.findByLoginId(u.loginId()).isEmpty()) {
                userMapper.insert(u.loginId(), u.displayName(), passwordEncoder.encode(u.initialPassword()), u.role());
                log.info("시연 계정 생성: {} ({})", u.loginId(), u.role());
            }
        }
    }
}
