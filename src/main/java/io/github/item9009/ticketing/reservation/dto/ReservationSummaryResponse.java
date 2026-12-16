package io.github.item9009.ticketing.reservation.dto;

import java.time.LocalDateTime;

import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.reservation.domain.Reservation;
import io.github.item9009.ticketing.reservation.domain.ReservationStatus;

/** R2 목록 항목. 좌석 상세 대신 개수만 보여 줍니다. */
public record ReservationSummaryResponse(
        String reservationNo, ReservationStatus status, String performanceTitle, String venueName,
        LocalDateTime scheduleStartAt, long seatCount, int totalPrice, LocalDateTime confirmedAt,
        boolean cancellable) {

    public static ReservationSummaryResponse of(Reservation reservation, long seatCount, LocalDateTime now) {
        Performance performance = reservation.getSchedule().getPerformance();
        return new ReservationSummaryResponse(reservation.getReservationNo(), reservation.getStatus(),
                performance.getTitle(), performance.getVenueName(), reservation.getSchedule().getStartAt(),
                seatCount, reservation.getTotalPrice(), reservation.getConfirmedAt(),
                reservation.isCancellable(now));
    }
}
