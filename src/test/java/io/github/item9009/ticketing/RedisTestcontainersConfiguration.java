package io.github.item9009.ticketing;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;

/**
 * Redis 분산락(#43) 테스트용 Redis 컨테이너. Redis를 쓰는 테스트만 {@code @Import}한다.
 * 다른 테스트가 컨테이너를 하나 더 띄우느라 느려지지 않게 {@link TestcontainersConfiguration}과 나눴다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class RedisTestcontainersConfiguration {

    private static final int REDIS_PORT = 6379;

    @Bean(destroyMethod = "stop")
    GenericContainer<?> redisContainer() {
        return new GenericContainer<>("redis:7.4").withExposedPorts(REDIS_PORT);
    }

    @Bean
    DynamicPropertyRegistrar redisProperties(GenericContainer<?> redisContainer) {
        return registry -> {
            registry.add("app.redis.host", redisContainer::getHost);
            registry.add("app.redis.port", () -> redisContainer.getMappedPort(REDIS_PORT));
        };
    }
}
