package io.github.item9009.ticketing.performance.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.item9009.ticketing.global.config.OpenApiConfig;
import io.github.item9009.ticketing.performance.dto.PerformanceCreateRequest;
import io.github.item9009.ticketing.performance.dto.PerformanceDetailResponse;
import io.github.item9009.ticketing.performance.dto.ScheduleCreateRequest;
import io.github.item9009.ticketing.performance.dto.ScheduleCreateResponse;
import io.github.item9009.ticketing.performance.dto.StatusChangeRequest;
import io.github.item9009.ticketing.performance.service.AdminPerformanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** ADMIN 권한은 SecurityConfig의 /api/v1/admin/** 규칙에서 검사합니다. */
@Tag(name = "관리자")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@RestController
@RequestMapping("/api/v1/admin/performances")
@RequiredArgsConstructor
public class AdminPerformanceController {

    private final AdminPerformanceService adminPerformanceService;

    @Operation(summary = "M1. 공연 등록")
    @PostMapping
    ResponseEntity<PerformanceDetailResponse> create(@Valid @RequestBody PerformanceCreateRequest request) {
        PerformanceDetailResponse response = adminPerformanceService.createPerformance(request);
        return ResponseEntity.created(URI.create("/api/v1/performances/" + response.performanceId()))
                .body(response);
    }

    @Operation(summary = "M2. 공연 공개 상태 변경")
    @PatchMapping("/{performanceId}/status")
    PerformanceDetailResponse changeStatus(
            @PathVariable Long performanceId, @Valid @RequestBody StatusChangeRequest request) {
        return adminPerformanceService.changeStatus(performanceId, request.status());
    }

    @Operation(summary = "M3. 회차 등록")
    @PostMapping("/{performanceId}/schedules")
    ResponseEntity<ScheduleCreateResponse> createSchedule(
            @PathVariable Long performanceId, @Valid @RequestBody ScheduleCreateRequest request) {
        ScheduleCreateResponse response = adminPerformanceService.createSchedule(performanceId, request);
        return ResponseEntity.created(URI.create("/api/v1/schedules/" + response.scheduleId() + "/seats"))
                .body(response);
    }
}
