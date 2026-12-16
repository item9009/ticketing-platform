package io.github.item9009.ticketing.reservation.dto;

import io.github.item9009.ticketing.performance.domain.ScheduleSeat;
import io.github.item9009.ticketing.reservation.domain.ReservationSeat;

public record ReservationSeatResponse(String section, String seatRow, int seatNumber, String gradeName, int price) {

    public static ReservationSeatResponse of(ReservationSeat reservationSeat) {
        ScheduleSeat seat = reservationSeat.getScheduleSeat();
        return new ReservationSeatResponse(seat.getSection(), seat.getSeatRow(), seat.getSeatNumber(),
                seat.getSeatGrade().getName(), reservationSeat.getPrice());
    }
}
