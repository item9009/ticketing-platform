package io.github.item9009.ticketing.reservation;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.item9009.ticketing.reservation.ReservationRaceScenario.Result;
import io.github.item9009.ticketing.reservation.service.ReservationService;
import jakarta.persistence.EntityManager;

/**
 * 같은 좌석 1개에 N명이 동시에 예매하는 라운드를 돌리는 공통 틀 (#37).
 * 방식(락 없음, 비관적 락, ...)마다 {@code app.reservation.lock-strategy}가 다른 하위 클래스로 같은 조건에서 비교한다.
 * 다른 테스트와 달리 데이터를 실제로 커밋하므로 {@code @Transactional}을 쓰지 않는다.
 */
abstract class ReservationConcurrencyTestBase {

    static final int ROUNDS = 20;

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

    List<Result> rounds(int users) throws Exception {
        List<Result> results = new ArrayList<>();
        for (int round = 0; round < ROUNDS; round++) {
            results.add(scenario.run(users));
        }
        return results;
    }

    /** 라운드 결과를 한 줄로 출력한다. README 11장 표에 옮길 값이다. */
    void report(String label, int users, List<Result> results) {
        long duplicatedRounds = results.stream().filter(Result::duplicated).count();
        long extra = results.stream().mapToLong(Result::extraReservations).sum();
        long maxConfirmed = results.stream().mapToLong(Result::confirmedReservations).max().orElse(0);
        long statusMismatch = results.stream().filter(r -> !r.seatStatus().equals("RESERVED")).count();
        long avgMillis = (long) results.stream().mapToLong(Result::elapsedMillis).average().orElse(0);
        long maxMillis = results.stream().mapToLong(Result::elapsedMillis).max().orElse(0);
        var failures = new TreeMap<String, Integer>();
        results.forEach(r -> r.failures().forEach((k, v) -> failures.merge(k, v, Integer::sum)));
        System.out.printf("[동시성 %s] 동시 %d명 x %d라운드 | 중복 발생 %d/%d 라운드 | 초과 예매 합계 %d건 "
                        + "| 라운드 최대 CONFIRMED %d건 | 좌석이 RESERVED가 아닌 라운드 %d "
                        + "| 라운드 소요 평균 %dms 최대 %dms | 실패 사유 %s%n",
                label, users, results.size(), duplicatedRounds, results.size(), extra, maxConfirmed, statusMismatch,
                avgMillis, maxMillis, failures);
    }
}
