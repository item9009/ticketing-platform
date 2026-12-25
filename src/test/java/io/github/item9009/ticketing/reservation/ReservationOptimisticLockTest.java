package io.github.item9009.ticketing.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.error.ErrorCode;
import io.github.item9009.ticketing.member.domain.Member;
import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.performance.domain.PerformanceStatus;
import io.github.item9009.ticketing.performance.domain.Schedule;
import io.github.item9009.ticketing.performance.domain.ScheduleSeat;
import io.github.item9009.ticketing.performance.domain.SeatGrade;
import io.github.item9009.ticketing.performance.domain.SeatStatus;
import io.github.item9009.ticketing.performance.repository.ScheduleSeatRepository;
import io.github.item9009.ticketing.reservation.dto.ReservationRequest;
import io.github.item9009.ticketing.reservation.service.ReservationService;
import jakarta.persistence.EntityManager;

/** 낙관적 락(#41)의 버전 비교를 순서를 고정해 확인한다. 동시 경쟁은 {@link ReservationOptimisticLockConcurrencyTest}가 본다. */
@SpringBootTest(properties = "app.reservation.lock-strategy=optimistic")
@Import(TestcontainersConfiguration.class)
@Transactional
class ReservationOptimisticLockTest {

    @Autowired ReservationService reservationService;
    @Autowired ScheduleSeatRepository scheduleSeatRepository;
    @Autowired EntityManager em;

    private ScheduleSeat seat;
    private Schedule schedule;
    private Member member;
    private Member other;

    private void fixture() {
        LocalDateTime now = LocalDateTime.now();
        Performance performance = Performance.builder().title("낙관적 락").venueName("홀")
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusDays(30)).runningMinutes(120)
                .bookingOpenAt(now.minusDays(1)).build();
        em.persist(performance);
        performance.changeStatus(PerformanceStatus.OPEN);
        SeatGrade grade = SeatGrade.of(performance, "R", 132000);
        em.persist(grade);
        schedule = Schedule.of(performance, now.plusDays(7));
        em.persist(schedule);
        seat = ScheduleSeat.of(schedule, grade, "A", "1", 1);
        em.persist(seat);
        member = Member.user("a@example.com", "{noop}password", "회원A");
        other = Member.user("b@example.com", "{noop}password", "회원B");
        em.persist(member);
        em.persist(other);
        em.flush();
        em.clear();
    }

    @Test
    @DisplayName("P7: 읽은 버전과 같을 때만 좌석을 바꾸고 버전을 올린다. 같은 버전으로 다시 바꾸면 0행")
    void reserveIfVersionMatches() {
        fixture();
        LocalDateTime now = LocalDateTime.now();

        int first = scheduleSeatRepository.reserveIfVersionMatches(seat.getId(), 0, now);
        int second = scheduleSeatRepository.reserveIfVersionMatches(seat.getId(), 0, now);
        em.clear();

        ScheduleSeat reloaded = em.find(ScheduleSeat.class, seat.getId());
        assertThat(first).isEqualTo(1);
        assertThat(second).as("이미 버전이 올라가서 같은 버전으로는 바꿀 수 없다").isZero();
        assertThat(reloaded.getStatus()).isEqualTo(SeatStatus.RESERVED);
        assertThat(reloaded.getVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("P7: 예매하면 좌석 버전이 1 오르고, 같은 좌석을 다시 예매하면 SEAT_ALREADY_RESERVED")
    void reserveBumpsVersionAndRejectsSecond() {
        fixture();

        reservationService.reserve(member.getId(), new ReservationRequest(schedule.getId(), List.of(seat.getId())));
        em.flush();
        em.clear();

        assertThat(em.find(ScheduleSeat.class, seat.getId()).getVersion()).isEqualTo(1);
        assertThatThrownBy(() -> reservationService.reserve(
                other.getId(), new ReservationRequest(schedule.getId(), List.of(seat.getId()))))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_ALREADY_RESERVED));
    }
}
