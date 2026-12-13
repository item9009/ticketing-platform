package io.github.item9009.ticketing.performance.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.performance.domain.PerformanceStatus;
import io.github.item9009.ticketing.performance.domain.SeatGrade;

public record PerformanceDetailResponse(
        Long performanceId, String title, String venueName, LocalDate startDate, LocalDate endDate,
        int runningMinutes, LocalDateTime bookingOpenAt, PerformanceStatus status, List<Grade> seatGrades) {

    public record Grade(Long seatGradeId, String name, int price) {
    }

    public static PerformanceDetailResponse of(Performance p, List<SeatGrade> grades) {
        return new PerformanceDetailResponse(p.getId(), p.getTitle(), p.getVenueName(),
                p.getStartDate(), p.getEndDate(), p.getRunningMinutes(), p.getBookingOpenAt(), p.getStatus(),
                grades.stream().map(g -> new Grade(g.getId(), g.getName(), g.getPrice())).toList());
    }
}
