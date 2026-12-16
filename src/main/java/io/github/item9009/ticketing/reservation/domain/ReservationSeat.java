package io.github.item9009.ticketing.reservation.domain;

import io.github.item9009.ticketing.global.entity.BaseTimeEntity;
import io.github.item9009.ticketing.performance.domain.ScheduleSeat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "reservation_seat")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReservationSeat extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false)
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_seat_id", nullable = false)
    private ScheduleSeat scheduleSeat;

    /** 예매 당시 등급 가격의 스냅샷. 나중에 등급 가격이 바뀌어도 그대로입니다. */
    @Column(nullable = false)
    private int price;

    private ReservationSeat(Reservation reservation, ScheduleSeat scheduleSeat, int price) {
        this.reservation = reservation;
        this.scheduleSeat = scheduleSeat;
        this.price = price;
    }

    public static ReservationSeat of(Reservation reservation, ScheduleSeat scheduleSeat) {
        return new ReservationSeat(reservation, scheduleSeat, scheduleSeat.getSeatGrade().getPrice());
    }
}
