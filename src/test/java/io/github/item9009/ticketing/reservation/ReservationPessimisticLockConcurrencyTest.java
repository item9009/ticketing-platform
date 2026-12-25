package io.github.item9009.ticketing.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.reservation.ReservationRaceScenario.Result;

/** P7: 비관적 락(#40)을 적용하면 #37과 같은 시나리오에서 중복 예매와 교착이 사라진다. */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=60",
        "app.reservation.lock-strategy=pessimistic"})
@Import(TestcontainersConfiguration.class)
class ReservationPessimisticLockConcurrencyTest extends ReservationConcurrencyTestBase {

    @ParameterizedTest(name = "동시 사용자 {0}명")
    @ValueSource(ints = {2, 10, 50})
    @DisplayName("P7: 비관적 락이면 같은 좌석에 동시에 예매해도 한 명만 성공하고 중복·교착이 없다")
    void onlyOneSucceeds(int users) throws Exception {
        List<Result> results = rounds(users);
        report("비관적 락", users, results);

        assertThat(results).allSatisfy(r -> {
            assertThat(r.succeeded()).as("성공한 요청").isEqualTo(1);
            assertThat(r.confirmedReservations()).as("DB의 CONFIRMED 예매").isEqualTo(1);
            assertThat(r.seatStatus()).isEqualTo("RESERVED");
            // 진 요청은 교착(1213)이 아니라 정상적인 SEAT_ALREADY_RESERVED여야 한다.
            assertThat(r.failures()).containsOnlyKeys("SEAT_ALREADY_RESERVED");
            assertThat(r.failures().get("SEAT_ALREADY_RESERVED")).isEqualTo(users - 1);
        });
    }
}
