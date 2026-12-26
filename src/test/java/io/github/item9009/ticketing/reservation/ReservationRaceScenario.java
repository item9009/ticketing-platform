package io.github.item9009.ticketing.reservation;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.member.domain.Member;
import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.performance.domain.PerformanceStatus;
import io.github.item9009.ticketing.performance.domain.Schedule;
import io.github.item9009.ticketing.performance.domain.ScheduleSeat;
import io.github.item9009.ticketing.performance.domain.SeatGrade;
import io.github.item9009.ticketing.reservation.dto.ReservationRequest;
import io.github.item9009.ticketing.reservation.service.ReservationService;
import jakarta.persistence.EntityManager;

/**
 * 같은 좌석 하나에 N명이 동시에 예매를 요청하는 시나리오 (#37).
 *
 * <p>2개월차에 해결 방식(비관적 락·낙관적 락·분산락·DB 제약)을 바꿔 끼우며 같은 조건으로 비교할 수 있도록,
 * 요청은 {@link ReservationService#reserve}를 직접 호출하고 결과 집계는 DB에 실제 반영된 값으로만 합니다.
 * 데이터는 실제로 커밋하므로 끝나면 {@link #cleanUp()}으로 지웁니다.
 */
class ReservationRaceScenario {

    /** 한 라운드의 측정 결과. 모든 값은 요청이 다 끝난 뒤 DB에서 읽습니다. */
    record Result(
            int users,
            int succeeded,
            Map<String, Integer> failures,
            long confirmedReservations,
            String seatStatus,
            long elapsedMillis) {

        /** P7 위반: 좌석 하나에 CONFIRMED 예매가 둘 이상 */
        boolean duplicated() {
            return confirmedReservations > 1;
        }

        long extraReservations() {
            return Math.max(0, confirmedReservations - 1);
        }
    }

    private final ReservationService reservationService;
    private final TransactionTemplate tx;
    private final JdbcTemplate jdbc;
    private final EntityManager em;

    private final List<Long> memberIds = new ArrayList<>();
    private final List<Long> performanceIds = new ArrayList<>();

    ReservationRaceScenario(ReservationService reservationService, TransactionTemplate tx, JdbcTemplate jdbc,
            EntityManager em) {
        this.reservationService = reservationService;
        this.tx = tx;
        this.jdbc = jdbc;
        this.em = em;
    }

    /** 새 좌석 1개와 회원 {@code users}명을 만들고, 전원이 같은 순간에 그 좌석을 예매하게 합니다. */
    Result run(int users) throws Exception {
        return race(prepare(users));
    }

    /** 좌석 1개와 회원 {@code users}명을 커밋해 둔다. 요청은 {@link #race}에서 보낸다. */
    Fixture prepare(int users) {
        return tx.execute(status -> createFixture(users));
    }

    /** 같은 회차·같은 등급에 좌석을 하나 더 만든다 (좌석 여러 개를 함께 잡는 시나리오용). */
    Long addSeat(Fixture fixture, int seatNumber) {
        return tx.execute(status -> {
            Long gradeId = jdbc.queryForObject(
                    "select seat_grade_id from schedule_seat where id = ?", Long.class, fixture.seatId);
            ScheduleSeat seat = ScheduleSeat.of(em.getReference(Schedule.class, fixture.scheduleId),
                    em.getReference(SeatGrade.class, gradeId), "A", "1", seatNumber);
            em.persist(seat);
            return seat.getId();
        });
    }

    Result race(Fixture fixture) throws Exception {
        int users = fixture.memberIds.size();
        ExecutorService executor = Executors.newFixedThreadPool(users);
        CountDownLatch ready = new CountDownLatch(users);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        try {
            for (Long memberId : fixture.memberIds) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    go.await();
                    try {
                        reservationService.reserve(memberId,
                                new ReservationRequest(fixture.scheduleId, List.of(fixture.seatId)));
                        return "OK";
                    } catch (BusinessException e) {
                        return e.getErrorCode().name();
                    } catch (RuntimeException e) {
                        return describe(e);
                    }
                }));
            }
            ready.await();
            long start = System.nanoTime();
            go.countDown();

            int succeeded = 0;
            Map<String, Integer> failures = new TreeMap<>();
            for (Future<String> future : futures) {
                String outcome = future.get(30, TimeUnit.SECONDS);
                if (outcome.equals("OK")) {
                    succeeded++;
                } else {
                    failures.merge(outcome, 1, Integer::sum);
                }
            }
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            return new Result(users, succeeded, failures,
                    confirmedReservations(fixture.seatId), seatStatus(fixture.seatId), elapsedMillis);
        } finally {
            executor.shutdownNow();
        }
    }

    /** 이 시나리오가 만든 행만 지웁니다. 다른 테스트와 관리자 계정은 건드리지 않습니다. */
    void cleanUp() {
        for (Long performanceId : performanceIds) {
            String scheduleIds = "select id from schedule where performance_id = " + performanceId;
            jdbc.update("delete rs from reservation_seat rs join reservation r on r.id = rs.reservation_id"
                    + " where r.schedule_id in (" + scheduleIds + ")");
            jdbc.update("delete from reservation where schedule_id in (" + scheduleIds + ")");
            jdbc.update("delete from schedule_seat where schedule_id in (" + scheduleIds + ")");
            jdbc.update("delete from schedule where performance_id = ?", performanceId);
            jdbc.update("delete from seat_grade where performance_id = ?", performanceId);
            jdbc.update("delete from performance where id = ?", performanceId);
        }
        for (Long memberId : memberIds) {
            jdbc.update("delete from member where id = ?", memberId);
        }
        performanceIds.clear();
        memberIds.clear();
    }

    /**
     * 실패 사유를 예외 이름과 MySQL 에러 코드로 나눕니다. 같은 {@code CannotAcquireLockException}이라도
     * 1213은 교착(deadlock), 1205는 락 대기 시간 초과라서 원인이 다릅니다. (#45)
     */
    private static String describe(RuntimeException e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.sql.SQLException sql) {
                return e.getClass().getSimpleName() + "(MySQL " + sql.getErrorCode() + ")";
            }
        }
        return e.getClass().getSimpleName();
    }

    record Fixture(Long scheduleId, Long seatId, List<Long> memberIds) {
    }

    private Fixture createFixture(int users) {
        LocalDateTime now = LocalDateTime.now();
        Performance performance = Performance.builder()
                .title("동시성 재현 공연")
                .venueName("테스트 홀")
                .startDate(LocalDate.now())
                .endDate(LocalDate.now().plusDays(30))
                .runningMinutes(120)
                .bookingOpenAt(now.minusDays(1))
                .build();
        em.persist(performance);
        performance.changeStatus(PerformanceStatus.OPEN);
        SeatGrade grade = SeatGrade.of(performance, "R", 132000);
        em.persist(grade);
        Schedule schedule = Schedule.of(performance, now.plusDays(7));
        em.persist(schedule);
        ScheduleSeat seat = ScheduleSeat.of(schedule, grade, "A", "1", 1);
        em.persist(seat);

        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < users; i++) {
            Member member = Member.user("race-" + UUID.randomUUID() + "@example.com", "{noop}password", "회원" + i);
            em.persist(member);
            ids.add(member.getId());
        }
        performanceIds.add(performance.getId());
        memberIds.addAll(ids);
        return new Fixture(schedule.getId(), seat.getId(), ids);
    }

    private long confirmedReservations(Long seatId) {
        return jdbc.queryForObject("""
                select count(*) from reservation_seat rs join reservation r on r.id = rs.reservation_id
                where rs.schedule_seat_id = ? and r.status = 'CONFIRMED'
                """, Long.class, seatId);
    }

    private String seatStatus(Long seatId) {
        return jdbc.queryForObject("select status from schedule_seat where id = ?", String.class, seatId);
    }
}
