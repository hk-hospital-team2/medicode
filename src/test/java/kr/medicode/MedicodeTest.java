package kr.medicode;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * 통합 시험에 이것 하나만 붙인다. 시험용 MariaDB 컨테이너 + test 프로필 + 시험용 시연 계정 비밀번호 + MockMvc(화면 요청 시험).
 * 모든 시험이 같은 설정을 쓰므로 컨테이너는 한 번만 뜨고 시험끼리 함께 쓴다.
 *
 * <pre>
 * &#64;MedicodeTest
 * class ItemServiceTests { ... }
 * </pre>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = "DEMO_PASSWORD=" + MedicodeTest.DEMO_PASSWORD)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureMockMvc
public @interface MedicodeTest {

    /** 시험 컨테이너 안에서만 쓰는 시연 계정 비밀번호(실제 비밀번호 아님). */
    String DEMO_PASSWORD = "test-only-password";
}
