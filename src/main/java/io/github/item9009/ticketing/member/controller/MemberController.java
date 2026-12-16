package io.github.item9009.ticketing.member.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.item9009.ticketing.global.config.OpenApiConfig;
import io.github.item9009.ticketing.global.security.LoginMember;
import io.github.item9009.ticketing.member.dto.MemberResponse;
import io.github.item9009.ticketing.member.dto.SignupRequest;
import io.github.item9009.ticketing.member.dto.SignupResponse;
import io.github.item9009.ticketing.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "회원·인증")
@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    @Operation(summary = "A1. 회원가입")
    @PostMapping
    ResponseEntity<SignupResponse> signup(@Valid @RequestBody SignupRequest request) {
        return ResponseEntity.created(URI.create("/api/v1/members/me")).body(memberService.signup(request));
    }

    @Operation(summary = "A3. 내 정보 조회")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    @GetMapping("/me")
    MemberResponse me(@Parameter(hidden = true) @AuthenticationPrincipal LoginMember loginMember) {
        return memberService.getMe(loginMember.memberId());
    }
}
