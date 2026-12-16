package io.github.item9009.ticketing.reservation.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import io.github.item9009.ticketing.reservation.domain.ReservationSeat;

public interface ReservationSeatRepository extends JpaRepository<ReservationSeat, Long> {

    /** P3: 이 회원이 이 회차에서 CONFIRMED 상태로 가진 좌석 수. 취소된 예매는 세지 않습니다. */
    @Query("""
            select count(rs) from ReservationSeat rs join rs.reservation r
            where r.schedule.id = :scheduleId and r.member.id = :memberId
              and r.status = io.github.item9009.ticketing.reservation.domain.ReservationStatus.CONFIRMED
            """)
    long countConfirmedSeats(Long scheduleId, Long memberId);

    @Query("""
            select rs from ReservationSeat rs
            join fetch rs.scheduleSeat ss join fetch ss.seatGrade
            where rs.reservation.id = :reservationId
            order by ss.section, length(ss.seatRow), ss.seatRow, ss.seatNumber
            """)
    List<ReservationSeat> findWithSeatByReservationId(Long reservationId);

    /** 목록에는 좌석 수만 필요해 예매마다 따로 조회하지 않고 한 번에 셉니다. */
    @Query("""
            select rs.reservation.id as reservationId, count(rs) as seatCount
            from ReservationSeat rs
            where rs.reservation.id in :reservationIds
            group by rs.reservation.id
            """)
    List<SeatCount> countByReservationIds(Collection<Long> reservationIds);

    interface SeatCount {
        Long getReservationId();

        long getSeatCount();
    }
}
