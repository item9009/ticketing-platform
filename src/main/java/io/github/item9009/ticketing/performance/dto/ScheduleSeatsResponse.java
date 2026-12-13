package io.github.item9009.ticketing.performance.dto;

import java.time.LocalDateTime;
import java.util.List;

import io.github.item9009.ticketing.performance.domain.SeatStatus;

public record ScheduleSeatsResponse(
        Long scheduleId, Long performanceId, LocalDateTime startAt, List<Grade> grades, List<Seat> seats) {

    public record Grade(Long seatGradeId, String name, int price, long totalSeats, long remainingSeats) {
    }

    public record Seat(Long scheduleSeatId, String section, String seatRow, int seatNumber,
                       Long seatGradeId, SeatStatus status) {
    }
}
