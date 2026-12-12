package io.github.item9009.ticketing;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class TicketingApplication {

    public static void main(String[] args) {
        // ADR-006: 실행 환경(EC2 등)의 기본 시간대와 관계없이 Asia/Seoul로 고정
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
        SpringApplication.run(TicketingApplication.class, args);
    }
}
