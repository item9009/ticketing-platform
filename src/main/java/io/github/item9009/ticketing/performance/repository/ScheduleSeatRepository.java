package io.github.item9009.ticketing.performance.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import io.github.item9009.ticketing.performance.domain.ScheduleSeat;
import io.github.item9009.ticketing.performance.dto.ScheduleSeatsResponse;

public interface ScheduleSeatRepository extends JpaRepository<ScheduleSeat, Long> {

    /** ADR-004: 잔여석은 COUNT로 계산합니다. 3개월차 측정 대상입니다. */
    @Query("""
            select s.schedule.id as scheduleId,
                   count(s.id) as totalSeats,
                   sum(case when s.status = io.github.item9009.ticketing.performance.domain.SeatStatus.AVAILABLE
                            then 1 else 0 end) as remainingSeats
            from ScheduleSeat s
            where s.schedule.id in :scheduleIds
            group by s.schedule.id
            """)
    List<SeatCount> countByScheduleIds(Collection<Long> scheduleIds);

    /** 좌석이 1,000석 정도라 엔티티 대신 필요한 컬럼만 조회합니다. 열은 "2"가 "10"보다 앞에 오도록 길이를 먼저 봅니다. */
    @Query("""
            select new io.github.item9009.ticketing.performance.dto.ScheduleSeatsResponse$Seat(
                       s.id, s.section, s.seatRow, s.seatNumber, s.seatGrade.id, s.status)
            from ScheduleSeat s
            where s.schedule.id = :scheduleId
            order by s.section, length(s.seatRow), s.seatRow, s.seatNumber
            """)
    List<ScheduleSeatsResponse.Seat> findSeats(Long scheduleId);

    interface SeatCount {
        Long getScheduleId();

        long getTotalSeats();

        long getRemainingSeats();
    }
}
