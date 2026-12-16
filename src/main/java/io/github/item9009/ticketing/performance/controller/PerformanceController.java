package io.github.item9009.ticketing.performance.controller;

import java.util.List;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.item9009.ticketing.global.util.PageResponse;
import io.github.item9009.ticketing.performance.domain.PerformanceStatus;
import io.github.item9009.ticketing.performance.dto.PerformanceDetailResponse;
import io.github.item9009.ticketing.performance.dto.PerformanceSummaryResponse;
import io.github.item9009.ticketing.performance.dto.ScheduleResponse;
import io.github.item9009.ticketing.performance.dto.ScheduleSeatsResponse;
import io.github.item9009.ticketing.performance.service.PerformanceQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "공연 조회")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PerformanceController {

    private final PerformanceQueryService performanceQueryService;

    @Operation(summary = "P1. 공연 목록")
    @GetMapping("/performances")
    PageResponse<PerformanceSummaryResponse> performances(
            @RequestParam(required = false) PerformanceStatus status,
            @ParameterObject
            @PageableDefault(size = 20, sort = "bookingOpenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return performanceQueryService.getPerformances(status, pageable);
    }

    @Operation(summary = "P2. 공연 상세")
    @GetMapping("/performances/{performanceId}")
    PerformanceDetailResponse performance(@PathVariable Long performanceId) {
        return performanceQueryService.getPerformance(performanceId);
    }

    @Operation(summary = "P3. 회차 목록")
    @GetMapping("/performances/{performanceId}/schedules")
    List<ScheduleResponse> schedules(@PathVariable Long performanceId) {
        return performanceQueryService.getSchedules(performanceId);
    }

    @Operation(summary = "P4. 좌석 배치도")
    @GetMapping("/schedules/{scheduleId}/seats")
    ScheduleSeatsResponse seats(@PathVariable Long scheduleId) {
        return performanceQueryService.getSeats(scheduleId);
    }
}
