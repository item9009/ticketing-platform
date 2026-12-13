package io.github.item9009.ticketing.performance.dto;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ScheduleCreateRequest(
        @NotNull(message = "필수 값입니다.") LocalDateTime startAt,
        @NotEmpty(message = "1개 이상이어야 합니다.") @Size(max = 1000, message = "1000개 이하여야 합니다.")
        List<@NotNull(message = "필수 값입니다.") @Valid SeatRange> seatLayout) {

    /** 한 열의 seatNumberFrom부터 seatNumberTo까지의 좌석 */
    public record SeatRange(
            @NotBlank(message = "필수 값입니다.") @Size(max = 20, message = "20자 이하여야 합니다.") String section,
            @NotBlank(message = "필수 값입니다.") @Size(max = 10, message = "10자 이하여야 합니다.") String seatRow,
            @NotNull(message = "필수 값입니다.") @Min(value = 1, message = "1 이상이어야 합니다.") Integer seatNumberFrom,
            @NotNull(message = "필수 값입니다.") @Min(value = 1, message = "1 이상이어야 합니다.") Integer seatNumberTo,
            @NotBlank(message = "필수 값입니다.") String gradeName) {
    }
}
