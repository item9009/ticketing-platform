package io.github.item9009.ticketing.member.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.item9009.ticketing.global.security.LoginMember;
import io.github.item9009.ticketing.member.dto.MemberResponse;
import io.github.item9009.ticketing.member.dto.SignupRequest;
import io.github.item9009.ticketing.member.dto.SignupResponse;
import io.github.item9009.ticketing.member.service.MemberService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    @PostMapping
    ResponseEntity<SignupResponse> signup(@Valid @RequestBody SignupRequest request) {
        return ResponseEntity.created(URI.create("/api/v1/members/me")).body(memberService.signup(request));
    }

    @GetMapping("/me")
    MemberResponse me(@AuthenticationPrincipal LoginMember loginMember) {
        return memberService.getMe(loginMember.memberId());
    }
}
