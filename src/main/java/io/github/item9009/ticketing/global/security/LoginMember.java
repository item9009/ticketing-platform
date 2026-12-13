package io.github.item9009.ticketing.global.security;

import io.github.item9009.ticketing.member.domain.Role;

/** 토큰에서 읽은 로그인 회원. 컨트롤러에서 @AuthenticationPrincipal로 받습니다. */
public record LoginMember(Long memberId, Role role) {
}
