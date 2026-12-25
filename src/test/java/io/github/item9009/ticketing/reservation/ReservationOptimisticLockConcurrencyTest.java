package io.github.item9009.ticketing.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.reservation.ReservationRaceScenario.Result;

/**
 * P7: 낙관적 락(#41)은 갱신 손실을 막아 중복 예매는 사라지지만, FK 검사의 S 락 뒤에 UPDATE의 X 락을 요구하는
 * 교착(#45)은 그대로 남을 것으로 예상했다. 이 테스트는 중복 0을 검증하고, 교착 실패가 얼마나 남는지 출력한다.
 */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=60",
        "app.reservation.lock-strategy=optimistic"})
@Import(TestcontainersConfiguration.class)
class ReservationOptimisticLockConcurrencyTest extends ReservationConcurrencyTestBase {

    private static final Set<String> EXPECTED_FAILURES =
            Set.of("SEAT_ALREADY_RESERVED", "CannotAcquireLockException(MySQL 1213)");

    @ParameterizedTest(name = "동시 사용자 {0}명")
    @ValueSource(ints = {2, 10, 50})
    @DisplayName("P7: 낙관적 락이면 같은 좌석에 동시에 예매해도 한 명만 성공하고 중복이 없다")
    void onlyOneSucceeds(int users) throws Exception {
        List<Result> results = rounds(users);
        report("낙관적 락", users, results);

        assertThat(results).allSatisfy(r -> {
            assertThat(r.succeeded()).as("성공한 요청").isEqualTo(1);
            assertThat(r.confirmedReservations()).as("DB의 CONFIRMED 예매").isEqualTo(1);
            assertThat(r.seatStatus()).isEqualTo("RESERVED");
            assertThat(r.failures().keySet()).as("실패 사유").isSubsetOf(EXPECTED_FAILURES);
        });
    }
}
