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

    /** 예매할 좌석을 등급(가격)과 함께 읽습니다. 다른 회차의 좌석은 결과에서 빠집니다. 락은 걸지 않습니다. (ADR-002) */
    @Query("""
            select s from ScheduleSeat s join fetch s.seatGrade
            where s.schedule.id = :scheduleId and s.id in :ids
            order by s.section, length(s.seatRow), s.seatRow, s.seatNumber
            """)
    List<ScheduleSeat> findWithGradeByScheduleIdAndIdIn(Long scheduleId, Collection<Long> ids);

    interface SeatCount {
        Long getScheduleId();

        long getTotalSeats();

        long getRemainingSeats();
    }
}
