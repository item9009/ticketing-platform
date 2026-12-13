package io.github.item9009.ticketing.member.service;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import io.github.item9009.ticketing.member.domain.Member;
import io.github.item9009.ticketing.member.domain.Role;
import io.github.item9009.ticketing.member.dto.PasswordPolicy;
import io.github.item9009.ticketing.member.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;

/** 환경 변수가 있을 때만 ADMIN 계정을 만듭니다. (ADR-009) */
@Slf4j
@Component
public class AdminInitializer implements ApplicationRunner {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminInitializer(
            MemberRepository memberRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.email:}") String email,
            @Value("${app.admin.password:}") String password) {
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            return;
        }
        Optional<Member> existing = memberRepository.findByEmail(email);
        if (existing.isPresent()) {
            // 누군가 이 이메일로 먼저 가입했다면 ADMIN이 없는 상태이므로 알립니다.
            if (existing.get().getRole() != Role.ADMIN) {
                log.warn("ADMIN_EMAIL을 일반 회원이 사용 중이라 ADMIN 계정을 만들지 않았습니다.");
            }
            return;
        }
        if (!password.matches(PasswordPolicy.REGEX)) {
            throw new IllegalStateException("ADMIN_PASSWORD 형식 오류: " + PasswordPolicy.MESSAGE);
        }
        memberRepository.save(Member.admin(email, passwordEncoder.encode(password), "관리자"));
        log.info("ADMIN 계정을 생성했습니다.");
    }
}
