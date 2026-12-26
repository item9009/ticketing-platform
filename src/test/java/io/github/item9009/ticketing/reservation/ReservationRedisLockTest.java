package io.github.item9009.ticketing.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.item9009.ticketing.RedisTestcontainersConfiguration;
import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.security.JwtProvider;
import io.github.item9009.ticketing.member.domain.Role;
import io.github.item9009.ticketing.reservation.ReservationRaceScenario.Fixture;
import io.github.item9009.ticketing.reservation.dto.ReservationRequest;
import io.github.item9009.ticketing.reservation.service.ReservationFacade;
import jakarta.persistence.EntityManager;

/** Redis 분산락(#43)의 락 대기 초과 응답, 락 해제, 좌석 여러 개를 서로 다른 순서로 요청할 때의 교착 여부. */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=20",
        "app.reservation.lock-strategy=redis",
        "app.reservation.lock-wait=1s"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RedisTestcontainersConfiguration.class})
class ReservationRedisLockTest {

    private static final String KEY_PREFIX = "lock:schedule-seat:";

    @Autowired ReservationFacade reservationFacade;
    @Autowired RedissonClient redisson;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @Autowired MockMvc mockMvc;
    @Autowired JwtProvider jwtProvider;

    private ReservationRaceScenario scenario;
    private ExecutorService executor;

    @BeforeEach
    void setUp() {
        scenario = new ReservationRaceScenario(reservationFacade, tx, jdbc, em);
        executor = Executors.newCachedThreadPool();
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
        scenario.cleanUp();
    }

    @Test
    @DisplayName("P7: 다른 요청이 좌석 락을 쥐고 있어 대기 시간이 지나면 409 SEAT_BUSY, 풀리면 예매된다")
    void lockWaitTimeout() throws Exception {
        Fixture f = scenario.prepare(1);
        RLock held = redisson.getLock(KEY_PREFIX + f.seatId());
        // 락 소유자는 스레드 단위라, 다른 스레드가 쥔 것처럼 만든다 (같은 스레드면 재진입으로 통과한다).
        executor.submit(() -> held.lock(30, TimeUnit.SECONDS)).get(5, TimeUnit.SECONDS);

        mockMvc.perform(post("/api/v1/reservations")
                        .header("Authorization", "Bearer " + jwtProvider.issue(f.memberIds().get(0), Role.USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduleId\": " + f.scheduleId() + ", \"scheduleSeatIds\": [" + f.seatId() + "]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEAT_BUSY"));

        held.forceUnlock();
        assertThat(scenario.race(f).succeeded()).isEqualTo(1);
    }

    @Test
    @DisplayName("P7: 예매가 끝나면 성공이든 실패든 좌석 락이 풀린다")
    void locksAreReleased() throws Exception {
        Fixture f = scenario.prepare(2);
        Long member1 = f.memberIds().get(0);
        Long member2 = f.memberIds().get(1);
        RLock lock = redisson.getLock(KEY_PREFIX + f.seatId());

        reservationFacade.reserve(member1, new ReservationRequest(f.scheduleId(), List.of(f.seatId())));
        assertThat(lock.isLocked()).as("성공 뒤").isFalse();

        assertThatThrownBy(() -> reservationFacade.reserve(member2,
                        new ReservationRequest(f.scheduleId(), List.of(f.seatId()))))
                .isInstanceOf(BusinessException.class);
        assertThat(lock.isLocked()).as("실패 뒤").isFalse();
    }

    @Test
    @DisplayName("P7: 좌석 두 개를 서로 반대 순서로 동시에 요청해도 교착 없이 한 명만 성공한다")
    void oppositeOrderDoesNotDeadlock() throws Exception {
        for (int round = 0; round < 20; round++) {
            Fixture f = scenario.prepare(2);
            Long a = f.seatId();
            Long b = scenario.addSeat(f, 2);
            List<Long> m = f.memberIds();

            CountDownLatch go = new CountDownLatch(1);
            List<Future<String>> futures = new ArrayList<>();
            futures.add(executor.submit(() -> attempt(go, m.get(0), f.scheduleId(), List.of(a, b))));
            futures.add(executor.submit(() -> attempt(go, m.get(1), f.scheduleId(), List.of(b, a))));
            go.countDown();
            List<String> outcomes = new ArrayList<>();
            for (Future<String> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS));
            }

            assertThat(outcomes).as("라운드 %d", round).containsExactlyInAnyOrder("OK", "SEAT_ALREADY_RESERVED");
        }
    }

    private String attempt(CountDownLatch go, Long memberId, Long scheduleId, List<Long> seatIds) throws Exception {
        go.await();
        try {
            reservationFacade.reserve(memberId, new ReservationRequest(scheduleId, seatIds));
            return "OK";
        } catch (BusinessException e) {
            return e.getErrorCode().name();
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName();
        }
    }
}
