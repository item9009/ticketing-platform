package io.github.item9009.ticketing.reservation.controller;

import java.net.URI;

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

import io.github.item9009.ticketing.global.security.LoginMember;
import io.github.item9009.ticketing.global.util.PageResponse;
import io.github.item9009.ticketing.reservation.domain.ReservationStatus;
import io.github.item9009.ticketing.reservation.dto.ReservationDetailResponse;
import io.github.item9009.ticketing.reservation.dto.ReservationRequest;
import io.github.item9009.ticketing.reservation.dto.ReservationResponse;
import io.github.item9009.ticketing.reservation.dto.ReservationSummaryResponse;
import io.github.item9009.ticketing.reservation.service.ReservationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;

    @PostMapping("/reservations")
    ResponseEntity<ReservationResponse> reserve(
            @AuthenticationPrincipal LoginMember loginMember, @Valid @RequestBody ReservationRequest request) {
        ReservationResponse response = reservationService.reserve(loginMember.memberId(), request);
        return ResponseEntity.created(URI.create("/api/v1/reservations/" + response.reservationNo()))
                .body(response);
    }

    /** 정렬은 예매일시 최신순 고정이라 sort 파라미터는 무시합니다. */
    @GetMapping("/members/me/reservations")
    PageResponse<ReservationSummaryResponse> myReservations(
            @AuthenticationPrincipal LoginMember loginMember,
            @RequestParam(required = false) ReservationStatus status,
            @PageableDefault(size = 20) Pageable pageable) {
        return reservationService.getMyReservations(loginMember.memberId(), status, pageable);
    }

    @GetMapping("/reservations/{reservationNo}")
    ReservationDetailResponse reservation(
            @AuthenticationPrincipal LoginMember loginMember, @PathVariable String reservationNo) {
        return reservationService.getReservation(loginMember.memberId(), reservationNo);
    }

    @PostMapping("/reservations/{reservationNo}/cancel")
    ReservationDetailResponse cancel(
            @AuthenticationPrincipal LoginMember loginMember, @PathVariable String reservationNo) {
        return reservationService.cancel(loginMember.memberId(), reservationNo);
    }
}
