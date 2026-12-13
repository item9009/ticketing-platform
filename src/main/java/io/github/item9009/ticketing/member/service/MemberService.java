package io.github.item9009.ticketing.member.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.error.ErrorCode;
import io.github.item9009.ticketing.member.domain.Member;
import io.github.item9009.ticketing.member.dto.MemberResponse;
import io.github.item9009.ticketing.member.dto.SignupRequest;
import io.github.item9009.ticketing.member.dto.SignupResponse;
import io.github.item9009.ticketing.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public SignupResponse signup(SignupRequest request) {
        if (memberRepository.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.MEMBER_EMAIL_DUPLICATED);
        }
        Member member = Member.user(
                request.email(), passwordEncoder.encode(request.password()), request.name());
        try {
            return SignupResponse.from(memberRepository.saveAndFlush(member));
        } catch (DataIntegrityViolationException e) {
            // 동시에 같은 이메일로 가입하면 위의 검사를 함께 통과하므로, UNIQUE 제약 위반도 같은 에러로 응답합니다.
            throw new BusinessException(ErrorCode.MEMBER_EMAIL_DUPLICATED);
        }
    }

    public MemberResponse getMe(Long memberId) {
        return memberRepository.findById(memberId)
                .map(MemberResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_UNAUTHORIZED));
    }
}
