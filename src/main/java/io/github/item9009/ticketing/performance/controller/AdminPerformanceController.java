package io.github.item9009.ticketing.performance.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.item9009.ticketing.performance.dto.PerformanceCreateRequest;
import io.github.item9009.ticketing.performance.dto.PerformanceDetailResponse;
import io.github.item9009.ticketing.performance.dto.ScheduleCreateRequest;
import io.github.item9009.ticketing.performance.dto.ScheduleCreateResponse;
import io.github.item9009.ticketing.performance.dto.StatusChangeRequest;
import io.github.item9009.ticketing.performance.service.AdminPerformanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** ADMIN 권한은 SecurityConfig의 /api/v1/admin/** 규칙에서 검사합니다. */
@RestController
@RequestMapping("/api/v1/admin/performances")
@RequiredArgsConstructor
public class AdminPerformanceController {

    private final AdminPerformanceService adminPerformanceService;

    @PostMapping
    ResponseEntity<PerformanceDetailResponse> create(@Valid @RequestBody PerformanceCreateRequest request) {
        PerformanceDetailResponse response = adminPerformanceService.createPerformance(request);
        return ResponseEntity.created(URI.create("/api/v1/performances/" + response.performanceId()))
                .body(response);
    }

    @PatchMapping("/{performanceId}/status")
    PerformanceDetailResponse changeStatus(
            @PathVariable Long performanceId, @Valid @RequestBody StatusChangeRequest request) {
        return adminPerformanceService.changeStatus(performanceId, request.status());
    }

    @PostMapping("/{performanceId}/schedules")
    ResponseEntity<ScheduleCreateResponse> createSchedule(
            @PathVariable Long performanceId, @Valid @RequestBody ScheduleCreateRequest request) {
        ScheduleCreateResponse response = adminPerformanceService.createSchedule(performanceId, request);
        return ResponseEntity.created(URI.create("/api/v1/schedules/" + response.scheduleId() + "/seats"))
                .body(response);
    }
}
