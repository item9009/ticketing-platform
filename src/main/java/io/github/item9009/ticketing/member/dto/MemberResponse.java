package io.github.item9009.ticketing.member.dto;

import io.github.item9009.ticketing.member.domain.Member;
import io.github.item9009.ticketing.member.domain.Role;

public record MemberResponse(Long memberId, String email, String name, Role role) {

    public static MemberResponse from(Member member) {
        return new MemberResponse(member.getId(), member.getEmail(), member.getName(), member.getRole());
    }
}
