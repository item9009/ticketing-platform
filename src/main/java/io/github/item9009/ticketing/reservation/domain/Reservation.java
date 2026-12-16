package io.github.item9009.ticketing.reservation.domain;

import java.time.LocalDateTime;

import io.github.item9009.ticketing.global.entity.BaseTimeEntity;
import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.error.ErrorCode;
import io.github.item9009.ticketing.member.domain.Member;
import io.github.item9009.ticketing.performance.domain.Schedule;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "reservation")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reservation extends BaseTimeEntity {

    /** P2(한 번에), P3(회차당 누적) 모두 4석입니다. */
    public static final int MAX_SEATS = 4;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 외부에는 id 대신 이 번호만 노출합니다. (ADR-007) */
    @Column(length = 64, nullable = false, unique = true)
    private String reservationNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private Schedule schedule;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private ReservationStatus status;

    @Column(nullable = false)
    private int totalPrice;

    private LocalDateTime confirmedAt;

    private LocalDateTime cancelledAt;

    private Reservation(String reservationNo, Member member, Schedule schedule, int totalPrice, LocalDateTime now) {
        this.reservationNo = reservationNo;
        this.member = member;
        this.schedule = schedule;
        this.totalPrice = totalPrice;
        this.status = ReservationStatus.CONFIRMED;
        this.confirmedAt = now;
    }

    /** P5: MVP는 요청 즉시 확정합니다. */
    public static Reservation confirm(String reservationNo, Member member, Schedule schedule,
                                      int totalPrice, LocalDateTime now) {
        return new Reservation(reservationNo, member, schedule, totalPrice, now);
    }

    /** 예매 단위로만 취소합니다. 좌석 복구는 같은 트랜잭션에서 서비스가 합니다. (api-spec R4) */
    public void cancel(LocalDateTime now) {
        if (status == ReservationStatus.CANCELLED) {
            throw new BusinessException(ErrorCode.RESERVATION_ALREADY_CANCELLED);
        }
        if (!schedule.isCancellable(now)) {
            throw new BusinessException(ErrorCode.CANCEL_PERIOD_EXPIRED);
        }
        this.status = ReservationStatus.CANCELLED;
        this.cancelledAt = now;
    }

    public boolean isCancellable(LocalDateTime now) {
        return status == ReservationStatus.CONFIRMED && schedule.isCancellable(now);
    }
}
