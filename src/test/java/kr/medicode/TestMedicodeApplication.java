package kr.medicode;

import org.springframework.boot.SpringApplication;

/**
 * Docker 컨테이너 DB로 앱을 띄워 본다(.env 없이 화면만 빨리 볼 때). 끄면 데이터는 사라진다.
 * IntelliJ에서 이 파일의 main 을 실행한다. 시연 계정 비밀번호는 MedicodeTest.DEMO_PASSWORD.
 */
public class TestMedicodeApplication {

    public static void main(String[] args) {
        if (System.getProperty("DEMO_PASSWORD") == null) {
            System.setProperty("DEMO_PASSWORD", MedicodeTest.DEMO_PASSWORD);
        }
        SpringApplication.from(MedicodeApplication::main)
                .with(TestcontainersConfiguration.class)
                .withAdditionalProfiles("test")
                .run(args);
    }
}
