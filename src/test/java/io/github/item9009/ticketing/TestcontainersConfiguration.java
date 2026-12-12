package io.github.item9009.ticketing;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;

/**
 * 테스트용 MySQL 컨테이너. 로컬 compose.yaml과 같은 이미지·시간대를 사용합니다.
 * 실행하려면 Docker(Docker Desktop)가 켜져 있어야 합니다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    MySQLContainer mysqlContainer() {
        return new MySQLContainer("mysql:8.4")
                .withEnv("TZ", "Asia/Seoul")
                .withUrlParam("connectionTimeZone", "Asia/Seoul")
                .withUrlParam("forceConnectionTimeZoneToSession", "true");
    }
}
