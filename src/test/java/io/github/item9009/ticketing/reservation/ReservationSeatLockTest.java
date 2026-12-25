package io.github.item9009.ticketing.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.security.JwtProvider;
import io.github.item9009.ticketing.member.domain.Role;
import io.github.item9009.ticketing.reservation.ReservationRaceScenario.Fixture;
import io.github.item9009.ticketing.reservation.dto.ReservationRequest;
import io.github.item9009.ticketing.reservation.service.ReservationService;
import jakarta.persistence.EntityManager;

/** 비관적 락(#40)의 락 대기 초과 응답과, 좌석 여러 개를 서로 다른 순서로 요청할 때의 교착 여부. */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=20",
        "spring.datasource.hikari.connection-init-sql=SET SESSION innodb_lock_wait_timeout=1",
        "app.reservation.lock-strategy=pessimistic"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ReservationSeatLockTest {

    @Autowired ReservationService reservationService;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @Autowired DataSource dataSource;
    @Autowired MockMvc mockMvc;
    @Autowired JwtProvider jwtProvider;

    private ReservationRaceScenario scenario;

    @BeforeEach
    void setUp() {
        scenario = new ReservationRaceScenario(reservationService, tx, jdbc, em);
    }

    @AfterEach
    void tearDown() {
        scenario.cleanUp();
    }

    @Test
    @DisplayName("P7: 다른 요청이 좌석을 잠그고 있어 락 대기 시간이 지나면 409 SEAT_BUSY")
    void lockWaitTimeout() throws Exception {
        Fixture f = scenario.prepare(1);

        try (Connection holder = dataSource.getConnection()) {
            holder.setAutoCommit(false);
            try (PreparedStatement ps = holder.prepareStatement("select id from schedule_seat where id = ? for update")) {
                ps.setLong(1, f.seatId());
                ps.executeQuery();
            }

            mockMvc.perform(post("/api/v1/reservations")
                            .header("Authorization", "Bearer " + jwtProvider.issue(f.memberIds().get(0), Role.USER))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"scheduleId\": " + f.scheduleId() + ", \"scheduleSeatIds\": [" + f.seatId() + "]}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("SEAT_BUSY"));
            holder.rollback();
        }

        // 락을 놓은 뒤에는 같은 좌석을 예매할 수 있다.
        assertThat(scenario.race(f).succeeded()).isEqualTo(1);
    }

    @Test
    @DisplayName("P7: 좌석 두 개를 서로 반대 순서로 동시에 요청해도 교착 없이 한 명만 성공한다")
    void oppositeOrderDoesNotDeadlock() throws Exception {
        for (int round = 0; round < 20; round++) {
            Fixture f = scenario.prepare(2);
            Long a = f.seatId();
            Long b = scenario.addSeat(f, 2);
            List<Long> m = f.memberIds();

            ExecutorService executor = Executors.newFixedThreadPool(2);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<String>> futures = new ArrayList<>();
            futures.add(executor.submit(() -> attempt(go, m.get(0), f.scheduleId(), List.of(a, b))));
            futures.add(executor.submit(() -> attempt(go, m.get(1), f.scheduleId(), List.of(b, a))));
            go.countDown();
            List<String> outcomes = new ArrayList<>();
            for (Future<String> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS));
            }
            executor.shutdownNow();

            assertThat(outcomes).as("라운드 %d", round).containsExactlyInAnyOrder("OK", "SEAT_ALREADY_RESERVED");
        }
    }

    private String attempt(CountDownLatch go, Long memberId, Long scheduleId, List<Long> seatIds) throws Exception {
        go.await();
        try {
            reservationService.reserve(memberId, new ReservationRequest(scheduleId, seatIds));
            return "OK";
        } catch (BusinessException e) {
            return e.getErrorCode().name();
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName();
        }
    }
}
