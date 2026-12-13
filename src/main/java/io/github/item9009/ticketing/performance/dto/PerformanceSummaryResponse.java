package io.github.item9009.ticketing.performance.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.performance.domain.PerformanceStatus;

/** minPrice는 좌석 등급이 없으면 null입니다. */
public record PerformanceSummaryResponse(
        Long performanceId, String title, String venueName, LocalDate startDate, LocalDate endDate,
        LocalDateTime bookingOpenAt, PerformanceStatus status, Integer minPrice) {

    public static PerformanceSummaryResponse of(Performance p, Integer minPrice) {
        return new PerformanceSummaryResponse(p.getId(), p.getTitle(), p.getVenueName(),
                p.getStartDate(), p.getEndDate(), p.getBookingOpenAt(), p.getStatus(), minPrice);
    }
}
