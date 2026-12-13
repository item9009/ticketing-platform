package io.github.item9009.ticketing.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.member.domain.Member;
import io.github.item9009.ticketing.member.domain.Role;
import io.github.item9009.ticketing.member.repository.MemberRepository;
import io.github.item9009.ticketing.member.service.AdminInitializer;

// 개발자 PC의 ADMIN_* 환경 변수로 계정이 미리 생기면 검증이 틀어지므로 비워 둡니다.
@SpringBootTest(properties = {"app.admin.email=", "app.admin.password="})
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminInitializerTest {

    private static final String EMAIL = "admin@example.com";

    @Autowired
    MemberRepository memberRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("ADR-009: 환경 변수가 있으면 ADMIN을 한 번만 만든다")
    void createsAdminOnce() throws Exception {
        run(EMAIL, "Passw0rd!");
        run(EMAIL, "Passw0rd!");

        assertThat(memberRepository.findAll())
                .extracting(Member::getEmail, Member::getRole)
                .containsExactly(tuple(EMAIL, Role.ADMIN));
    }

    @Test
    @DisplayName("ADR-009: 환경 변수가 하나라도 없으면 만들지 않는다")
    void skipsWithoutProperties() throws Exception {
        run("", "Passw0rd!");
        run(EMAIL, "");

        assertThat(memberRepository.count()).isZero();
    }

    @Test
    @DisplayName("ADR-009: 같은 이메일의 일반 회원은 ADMIN으로 바꾸지 않는다")
    void doesNotPromoteExistingMember() throws Exception {
        memberRepository.save(Member.user(EMAIL, "{noop}x", "회원"));

        run(EMAIL, "Passw0rd!");

        assertThat(memberRepository.findByEmail(EMAIL).orElseThrow().getRole()).isEqualTo(Role.USER);
    }

    @Test
    @DisplayName("ADR-009: 비밀번호 규칙에 맞지 않으면 시작에 실패한다")
    void rejectsWeakPassword() {
        assertThatThrownBy(() -> run(EMAIL, "weak"))
                .isInstanceOf(IllegalStateException.class);
    }

    private void run(String email, String password) {
        new AdminInitializer(memberRepository, passwordEncoder, email, password).run(null);
    }
}
