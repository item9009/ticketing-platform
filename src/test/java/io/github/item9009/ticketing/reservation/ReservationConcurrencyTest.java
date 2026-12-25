package io.github.item9009.ticketing.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.reservation.ReservationRaceScenario.Result;
import io.github.item9009.ticketing.reservation.service.ReservationService;
import jakarta.persistence.EntityManager;

/**
 * P7 중복 예매 재현 (#37, ADR-002). 락 없는 MVP 구현의 "변경 전" 기준선입니다.
 *
 * <p>같은 좌석 하나에 N명이 동시에 예매를 요청하는 라운드를 여러 번 돌리고, 라운드마다 DB에 남은
 * CONFIRMED 예매 수를 셉니다. 정상이라면 항상 1건이어야 합니다.
 * 해결 방식을 적용한 뒤에는 {@link #REPRODUCED}를 {@code false}로 뒤집어 "중복 0건"을 검증합니다.
 * 다른 테스트와 달리 데이터를 실제로 커밋하므로 {@code @Transactional}을 쓰지 않습니다.
 */
@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=60")
@Import(TestcontainersConfiguration.class)
class ReservationConcurrencyTest {

    /** true: 중복 예매가 재현되어야 통과 (락 없음). 해결 후에는 false로 바꿔 중복이 없어야 통과시킨다. */
    private static final boolean REPRODUCED = true;
    private static final int ROUNDS = 20;

    @Autowired
    ReservationService reservationService;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager em;

    private ReservationRaceScenario scenario;

    @BeforeEach
    void setUp() {
        scenario = new ReservationRaceScenario(reservationService, tx, jdbc, em);
    }

    @AfterEach
    void tearDown() {
        scenario.cleanUp();
    }

    @ParameterizedTest(name = "동시 사용자 {0}명")
    @ValueSource(ints = {2, 10, 50})
    @DisplayName("P7: 같은 좌석에 동시에 예매하면 락이 없어 중복 예매가 생긴다 (ADR-002 재현)")
    void duplicateReservation(int users) throws Exception {
        List<Result> results = new ArrayList<>();
        for (int round = 0; round < ROUNDS; round++) {
            results.add(scenario.run(users));
        }
        report(users, results);

        long duplicatedRounds = results.stream().filter(Result::duplicated).count();
        if (REPRODUCED) {
            // 2명은 우연히 안 겹칠 수 있어 측정만 하고, 10명 이상일 때 재현을 요구한다.
            if (users >= 10) {
                assertThat(duplicatedRounds).as("중복 예매가 발생한 라운드 수").isPositive();
            }
        } else {
            assertThat(duplicatedRounds).as("중복 예매가 발생한 라운드 수").isZero();
            assertThat(results).allSatisfy(r -> {
                assertThat(r.succeeded()).isEqualTo(1);
                assertThat(r.confirmedReservations()).isEqualTo(1);
            });
        }
    }

    private void report(int users, List<Result> results) {
        long duplicatedRounds = results.stream().filter(Result::duplicated).count();
        long extra = results.stream().mapToLong(Result::extraReservations).sum();
        int maxConfirmed = (int) results.stream().mapToLong(Result::confirmedReservations).max().orElse(0);
        long statusMismatch = results.stream().filter(r -> !r.seatStatus().equals("RESERVED")).count();
        var failures = new java.util.TreeMap<String, Integer>();
        results.forEach(r -> r.failures().forEach((k, v) -> failures.merge(k, v, Integer::sum)));
        System.out.printf("[#37 재현] 동시 %d명 x %d라운드 | 중복 발생 %d/%d 라운드 | 초과 예매 합계 %d건 "
                        + "| 라운드 최대 CONFIRMED %d건 | 좌석이 RESERVED가 아닌 라운드 %d | 실패 사유 %s%n",
                users, results.size(), duplicatedRounds, results.size(), extra, maxConfirmed, statusMismatch, failures);
    }
}
