package io.github.item9009.ticketing.reservation.dto;

import java.time.LocalDateTime;
import java.util.List;

import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.reservation.domain.Reservation;
import io.github.item9009.ticketing.reservation.domain.ReservationSeat;
import io.github.item9009.ticketing.reservation.domain.ReservationStatus;

/** R3·R4 응답. R1에 venueName, cancelledAt, cancellable을 더한 형태입니다. */
public record ReservationDetailResponse(
        String reservationNo, ReservationStatus status, String performanceTitle, String venueName,
        LocalDateTime scheduleStartAt, List<ReservationSeatResponse> seats, int totalPrice,
        LocalDateTime confirmedAt, LocalDateTime cancelledAt, boolean cancellable) {

    public static ReservationDetailResponse of(Reservation reservation, List<ReservationSeat> seats,
                                               LocalDateTime now) {
        Performance performance = reservation.getSchedule().getPerformance();
        return new ReservationDetailResponse(reservation.getReservationNo(), reservation.getStatus(),
                performance.getTitle(), performance.getVenueName(), reservation.getSchedule().getStartAt(),
                seats.stream().map(ReservationSeatResponse::of).toList(), reservation.getTotalPrice(),
                reservation.getConfirmedAt(), reservation.getCancelledAt(), reservation.isCancellable(now));
    }
}
