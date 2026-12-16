package io.github.item9009.ticketing.reservation.dto;

import java.util.List;

import org.hibernate.validator.constraints.UniqueElements;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** 좌석 수 상한(P2)은 RESERVATION_SEAT_COUNT_EXCEEDED로 따로 응답하므로 여기서는 검사하지 않습니다. */
public record ReservationRequest(
        @NotNull(message = "필수 값입니다.") Long scheduleId,
        @NotEmpty(message = "1개 이상이어야 합니다.") @UniqueElements(message = "중복된 좌석이 있습니다.")
        List<@NotNull(message = "필수 값입니다.") Long> scheduleSeatIds) {
}
