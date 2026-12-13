package io.github.item9009.ticketing.member.dto;

import io.github.item9009.ticketing.member.domain.Member;

public record SignupResponse(Long memberId, String email, String name) {

    public static SignupResponse from(Member member) {
        return new SignupResponse(member.getId(), member.getEmail(), member.getName());
    }
}
