package io.github.item9009.ticketing.reservation.dto;

import java.time.LocalDateTime;
import java.util.List;

import io.github.item9009.ticketing.reservation.domain.Reservation;
import io.github.item9009.ticketing.reservation.domain.ReservationSeat;
import io.github.item9009.ticketing.reservation.domain.ReservationStatus;

/** R1 응답 */
public record ReservationResponse(
        String reservationNo, ReservationStatus status, String performanceTitle, LocalDateTime scheduleStartAt,
        List<ReservationSeatResponse> seats, int totalPrice, LocalDateTime confirmedAt) {

    public static ReservationResponse of(Reservation reservation, List<ReservationSeat> seats) {
        return new ReservationResponse(reservation.getReservationNo(), reservation.getStatus(),
                reservation.getSchedule().getPerformance().getTitle(), reservation.getSchedule().getStartAt(),
                seats.stream().map(ReservationSeatResponse::of).toList(),
                reservation.getTotalPrice(), reservation.getConfirmedAt());
    }
}
