package io.github.item9009.ticketing.reservation.service;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

/**
 * 예매번호: R + 회차 날짜(yyyyMMdd) + "-" + 랜덤 6자리. (api-spec R1, ADR-007)
 * 헷갈리는 문자(0, O, 1, I)는 쓰지 않습니다. 순서를 추측할 수 없도록 SecureRandom을 씁니다.
 */
@Component
public class ReservationNoGenerator {

    private static final String CHARACTERS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final int RANDOM_LENGTH = 6;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final SecureRandom random = new SecureRandom();

    public String generate(LocalDate scheduleDate) {
        StringBuilder builder = new StringBuilder("R").append(DATE.format(scheduleDate)).append('-');
        for (int i = 0; i < RANDOM_LENGTH; i++) {
            builder.append(CHARACTERS.charAt(random.nextInt(CHARACTERS.length())));
        }
        return builder.toString();
    }
}
