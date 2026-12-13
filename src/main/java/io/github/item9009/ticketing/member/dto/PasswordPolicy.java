package io.github.item9009.ticketing.member.dto;

/** 비밀번호 규칙 (api-spec A1). ASCII로 제한해 BCrypt의 72바이트 한도를 넘지 않게 합니다. */
public final class PasswordPolicy {

    public static final String REGEX =
            "^(?=.*[A-Za-z])(?=.*[0-9])(?=.*[^A-Za-z0-9])[\\x21-\\x7E]{8,20}$";

    public static final String MESSAGE = "8~20자이며 영문, 숫자, 특수문자를 각각 1개 이상 포함해야 합니다.";

    private PasswordPolicy() {
    }
}
