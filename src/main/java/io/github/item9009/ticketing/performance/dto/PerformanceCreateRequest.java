package io.github.item9009.ticketing.performance.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PerformanceCreateRequest(
        @NotBlank(message = "필수 값입니다.") @Size(max = 200, message = "200자 이하여야 합니다.") String title,
        @NotBlank(message = "필수 값입니다.") @Size(max = 100, message = "100자 이하여야 합니다.") String venueName,
        @NotNull(message = "필수 값입니다.") LocalDate startDate,
        @NotNull(message = "필수 값입니다.") LocalDate endDate,
        @NotNull(message = "필수 값입니다.") @Min(value = 1, message = "1 이상이어야 합니다.") Integer runningMinutes,
        @NotNull(message = "필수 값입니다.") LocalDateTime bookingOpenAt,
        @NotEmpty(message = "1개 이상이어야 합니다.") @Size(max = 20, message = "20개 이하여야 합니다.")
        List<@NotNull(message = "필수 값입니다.") @Valid Grade> seatGrades) {

    public record Grade(
            @NotBlank(message = "필수 값입니다.") @Size(max = 20, message = "20자 이하여야 합니다.") String name,
            @NotNull(message = "필수 값입니다.") @Min(value = 0, message = "0 이상이어야 합니다.") Integer price) {
    }
}
