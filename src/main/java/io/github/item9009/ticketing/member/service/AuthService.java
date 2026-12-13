package io.github.item9009.ticketing.member.service;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.error.ErrorCode;
import io.github.item9009.ticketing.global.security.JwtProvider;
import io.github.item9009.ticketing.member.domain.Member;
import io.github.item9009.ticketing.member.dto.LoginRequest;
import io.github.item9009.ticketing.member.dto.TokenResponse;
import io.github.item9009.ticketing.member.repository.MemberRepository;

@Service
public class AuthService {

    private static final int BCRYPT_MAX_BYTES = 72;

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final String dummyHash;

    public AuthService(MemberRepository memberRepository, PasswordEncoder passwordEncoder, JwtProvider jwtProvider) {
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider = jwtProvider;
        this.dummyHash = passwordEncoder.encode("dummy-password");
    }

    public TokenResponse login(LoginRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new BusinessException(ErrorCode.AUTH_INVALID_CREDENTIALS);
        }
        Optional<Member> member = memberRepository.findByEmail(request.email());
        // 없는 이메일도 해시 비교를 해서, 응답 시간으로 가입 여부를 알 수 없게 합니다.
        String hash = member.map(Member::getPassword).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(request.password(), hash);
        if (member.isEmpty() || !matches) {
            throw new BusinessException(ErrorCode.AUTH_INVALID_CREDENTIALS);
        }
        String token = jwtProvider.issue(member.get().getId(), member.get().getRole());
        return TokenResponse.bearer(token, jwtProvider.expiresInSeconds());
    }
}
