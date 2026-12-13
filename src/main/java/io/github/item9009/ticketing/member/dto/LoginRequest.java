package io.github.item9009.ticketing.member.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "필수 값입니다.") String email,
        @NotBlank(message = "필수 값입니다.") String password) {
}
