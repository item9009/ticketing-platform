package io.github.item9009.ticketing;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// 인증은 JWT 필터가 하므로, 기본 사용자를 만드는 자동 설정은 끕니다.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class TicketingApplication {

    public static void main(String[] args) {
        // ADR-006: 실행 환경(EC2 등)의 기본 시간대와 관계없이 Asia/Seoul로 고정
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
        SpringApplication.run(TicketingApplication.class, args);
    }
}
