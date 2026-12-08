package kr.medicode;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mariadb.MariaDBContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 자동 시험용 DB. 시험을 돌릴 때 MariaDB 컨테이너를 새로 띄우고, 끝나면 지운다.
 * 접속 주소·계정은 @ServiceConnection 이 자동으로 넣어 준다(.env 필요 없음).
 * 이미지 버전은 compose.yaml 과 같게 맞춘다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    static final String MARIADB_IMAGE = "mariadb:11.8";

    @Bean
    @ServiceConnection
    MariaDBContainer mariaDbContainer() {
        return new MariaDBContainer(DockerImageName.parse(MARIADB_IMAGE))
                .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_unicode_ci",
                        "--default-time-zone=+09:00");
    }
}
