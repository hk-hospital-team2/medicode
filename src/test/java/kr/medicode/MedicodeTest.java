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
 * 내 PC의 .env 에 공공데이터포털 키가 있어도 시험에서는 비워 바깥 API를 부르지 않는다(식약처 수집은 가짜 행으로 시험).
 * 모든 시험이 같은 설정을 쓰므로 컨테이너는 한 번만 뜨고 시험끼리 함께 쓴다.
 *
 * <pre>
 * &#64;MedicodeTest
 * class ItemServiceTests { ... }
 * </pre>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {"DEMO_PASSWORD=" + MedicodeTest.DEMO_PASSWORD, "public-api.service-key="})
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureMockMvc
public @interface MedicodeTest {

    /** 시험 컨테이너 안에서만 쓰는 시연 계정 비밀번호(실제 비밀번호 아님). */
    String DEMO_PASSWORD = "test-only-password";
}
