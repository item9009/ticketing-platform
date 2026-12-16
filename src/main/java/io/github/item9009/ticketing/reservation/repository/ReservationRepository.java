package io.github.item9009.ticketing.reservation.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import io.github.item9009.ticketing.reservation.domain.Reservation;
import io.github.item9009.ticketing.reservation.domain.ReservationStatus;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    boolean existsByReservationNo(String reservationNo);

    /** 본인 예매만 찾습니다. 남의 예매는 없는 것과 같게 처리합니다. (api-spec R3) */
    @Query("""
            select r from Reservation r
            join fetch r.schedule s join fetch s.performance
            where r.reservationNo = :reservationNo and r.member.id = :memberId
            """)
    Optional<Reservation> findOwned(String reservationNo, Long memberId);

    /** 회차·공연을 함께 읽어 목록에서 N+1이 생기지 않게 합니다. */
    @Query(value = """
            select r from Reservation r
            join fetch r.schedule s join fetch s.performance
            where r.member.id = :memberId and (:status is null or r.status = :status)
            """,
            countQuery = """
            select count(r) from Reservation r
            where r.member.id = :memberId and (:status is null or r.status = :status)
            """)
    Page<Reservation> findPageByMember(Long memberId, ReservationStatus status, Pageable pageable);
}
