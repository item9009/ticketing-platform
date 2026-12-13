package io.github.item9009.ticketing.performance.dto;

import java.time.LocalDateTime;

public record ScheduleResponse(
        Long scheduleId, LocalDateTime startAt, long totalSeats, long remainingSeats, boolean bookable) {
}
