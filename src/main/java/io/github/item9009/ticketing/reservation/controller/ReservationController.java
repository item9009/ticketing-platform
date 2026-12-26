package io.github.item9009.ticketing.reservation.controller;

import java.net.URI;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.item9009.ticketing.global.config.OpenApiConfig;
import io.github.item9009.ticketing.global.security.LoginMember;
import io.github.item9009.ticketing.global.util.PageResponse;
import io.github.item9009.ticketing.reservation.domain.ReservationStatus;
import io.github.item9009.ticketing.reservation.dto.ReservationDetailResponse;
import io.github.item9009.ticketing.reservation.dto.ReservationRequest;
import io.github.item9009.ticketing.reservation.dto.ReservationResponse;
import io.github.item9009.ticketing.reservation.dto.ReservationSummaryResponse;
import io.github.item9009.ticketing.reservation.service.ReservationFacade;
import io.github.item9009.ticketing.reservation.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "예매")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;
    private final ReservationFacade reservationFacade;

    @Operation(summary = "R1. 예매")
    @PostMapping("/reservations")
    ResponseEntity<ReservationResponse> reserve(
            @Parameter(hidden = true) @AuthenticationPrincipal LoginMember loginMember, @Valid @RequestBody ReservationRequest request) {
        ReservationResponse response = reservationFacade.reserve(loginMember.memberId(), request);
        return ResponseEntity.created(URI.create("/api/v1/reservations/" + response.reservationNo()))
                .body(response);
    }

    /** 정렬은 예매일시 최신순 고정이라 sort 파라미터는 무시합니다. */
    @Operation(summary = "R2. 내 예매 목록")
    @GetMapping("/members/me/reservations")
    PageResponse<ReservationSummaryResponse> myReservations(
            @Parameter(hidden = true) @AuthenticationPrincipal LoginMember loginMember,
            @RequestParam(required = false) ReservationStatus status,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return reservationService.getMyReservations(loginMember.memberId(), status, pageable);
    }

    @Operation(summary = "R3. 예매 상세")
    @GetMapping("/reservations/{reservationNo}")
    ReservationDetailResponse reservation(
            @Parameter(hidden = true) @AuthenticationPrincipal LoginMember loginMember, @PathVariable String reservationNo) {
        return reservationService.getReservation(loginMember.memberId(), reservationNo);
    }

    @Operation(summary = "R4. 예매 취소")
    @PostMapping("/reservations/{reservationNo}/cancel")
    ReservationDetailResponse cancel(
            @Parameter(hidden = true) @AuthenticationPrincipal LoginMember loginMember, @PathVariable String reservationNo) {
        return reservationService.cancel(loginMember.memberId(), reservationNo);
    }
}
