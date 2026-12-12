package io.github.item9009.ticketing.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * {@link io.github.item9009.ticketing.global.entity.BaseTimeEntity}의 생성일시·수정일시를 자동으로 채웁니다.
 * 메인 클래스가 아니라 별도 설정으로 두어, JPA를 쓰지 않는 슬라이스 테스트(@WebMvcTest 등)에서 오류가 나지 않게 합니다.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing
public class JpaAuditingConfig {
}
