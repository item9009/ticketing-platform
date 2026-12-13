package io.github.item9009.ticketing.performance.dto;

import java.time.LocalDateTime;

public record ScheduleCreateResponse(Long scheduleId, LocalDateTime startAt, int totalSeats) {
}
