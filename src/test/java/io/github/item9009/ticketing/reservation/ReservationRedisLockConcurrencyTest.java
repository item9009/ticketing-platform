package io.github.item9009.ticketing.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import io.github.item9009.ticketing.RedisTestcontainersConfiguration;
import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.reservation.ReservationRaceScenario.Result;

/**
 * P7: Redis 분산락(#43)은 한 번에 한 요청만 DB에 들어가게 하므로 중복도 교착도 없어야 한다.
 * 락 대기(5초)는 50명이 순서대로 처리되는 시간(수백 ms)보다 길어 SEAT_BUSY도 나오지 않을 것으로 본다.
 */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=60",
        "app.reservation.lock-strategy=redis"})
@Import({TestcontainersConfiguration.class, RedisTestcontainersConfiguration.class})
class ReservationRedisLockConcurrencyTest extends ReservationConcurrencyTestBase {

    @ParameterizedTest(name = "동시 사용자 {0}명")
    @ValueSource(ints = {2, 10, 50})
    @DisplayName("P7: Redis 분산락이면 같은 좌석에 동시에 예매해도 한 명만 성공하고 중복·교착이 없다")
    void onlyOneSucceeds(int users) throws Exception {
        List<Result> results = rounds(users);
        report("Redis 분산락", users, results);

        assertThat(results).allSatisfy(r -> {
            assertThat(r.succeeded()).as("성공한 요청").isEqualTo(1);
            assertThat(r.confirmedReservations()).as("DB의 CONFIRMED 예매").isEqualTo(1);
            assertThat(r.seatStatus()).isEqualTo("RESERVED");
            assertThat(r.failures().keySet()).as("실패 사유").containsOnly("SEAT_ALREADY_RESERVED");
        });
    }
}
