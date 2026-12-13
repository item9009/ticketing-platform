package io.github.item9009.ticketing.member.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank(message = "필수 값입니다.")
        @Email(message = "이메일 형식이 아닙니다.")
        @Size(max = 255, message = "255자 이하여야 합니다.")
        String email,

        @NotNull(message = "필수 값입니다.")
        @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.MESSAGE)
        String password,

        @NotBlank(message = "필수 값입니다.")
        @Size(max = 50, message = "50자 이하여야 합니다.")
        String name) {
}
