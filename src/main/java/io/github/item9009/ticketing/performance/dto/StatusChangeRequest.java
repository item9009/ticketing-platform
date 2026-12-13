package io.github.item9009.ticketing.performance.dto;

import io.github.item9009.ticketing.performance.domain.PerformanceStatus;
import jakarta.validation.constraints.NotNull;

public record StatusChangeRequest(@NotNull(message = "필수 값입니다.") PerformanceStatus status) {
}
