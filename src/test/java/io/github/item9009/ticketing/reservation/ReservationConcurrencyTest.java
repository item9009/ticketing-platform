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

/**
 * P7 중복 예매 재현 (#37, ADR-002). 락을 끈({@code none}) 구현의 "변경 전" 기준선입니다.
 * 락을 건 방식은 같은 시나리오를 {@link ReservationPessimisticLockConcurrencyTest} 같은 클래스로 검증합니다.
 */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=60",
        "app.reservation.lock-strategy=none"})
@Import(TestcontainersConfiguration.class)
class ReservationConcurrencyTest extends ReservationConcurrencyTestBase {

    @ParameterizedTest(name = "동시 사용자 {0}명")
    @ValueSource(ints = {2, 10, 50})
    @DisplayName("P7: 락이 없으면 같은 좌석에 동시에 예매할 때 중복 예매가 생긴다 (ADR-002 재현)")
    void duplicateReservation(int users) throws Exception {
        List<Result> results = rounds(users);
        report("락 없음", users, results);

        // 2명은 우연히 안 겹칠 수 있어 측정만 하고, 10명 이상일 때 재현을 요구한다. (#45)
        if (users >= 10) {
            assertThat(results.stream().filter(Result::duplicated).count())
                    .as("중복 예매가 발생한 라운드 수").isPositive();
        }
    }
}
