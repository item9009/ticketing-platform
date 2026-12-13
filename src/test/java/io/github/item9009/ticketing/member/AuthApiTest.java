package io.github.item9009.ticketing.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.global.security.JwtProperties;
import io.github.item9009.ticketing.global.security.JwtProvider;
import io.github.item9009.ticketing.member.domain.Member;
import io.github.item9009.ticketing.member.domain.Role;
import io.github.item9009.ticketing.member.repository.MemberRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class AuthApiTest {

    private static final String EMAIL = "minsu@example.com";
    private static final String PASSWORD = "Passw0rd!";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    MemberRepository memberRepository;

    @Autowired
    JwtProvider jwtProvider;

    @Autowired
    JwtProperties jwtProperties;

    @Test
    @DisplayName("A1: 가입하면 201이고 USER 권한이며 비밀번호는 해시로 저장된다")
    void signupSucceeds() throws Exception {
        signup(EMAIL, PASSWORD, "한민수")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/members/me"))
                .andExpect(jsonPath("$.memberId").isNumber())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.password").doesNotExist());

        Member member = memberRepository.findByEmail(EMAIL).orElseThrow();
        assertThat(member.getRole()).isEqualTo(Role.USER);
        assertThat(member.getPassword()).startsWith("{bcrypt}").doesNotContain(PASSWORD);
    }

    @Test
    @DisplayName("A1: 이미 가입한 이메일은 409 MEMBER_EMAIL_DUPLICATED (대소문자 무시)")
    void duplicatedEmail() throws Exception {
        signup(EMAIL, PASSWORD, "한민수").andExpect(status().isCreated());

        signup(EMAIL.toUpperCase(), PASSWORD, "다른 사람")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEMBER_EMAIL_DUPLICATED"))
                .andExpect(jsonPath("$.instance").value("/api/v1/members"))
                .andExpect(jsonPath("$.timestamp").isString());
    }

    @ParameterizedTest(name = "{0} / {1} / {2} → {3}")
    @CsvSource(delimiter = '|', textBlock = """
            not-an-email      | Passw0rd!             | 한민수 | email
            minsu@example.com | Pass0!a               | 한민수 | password
            minsu@example.com | Passw0rd!Passw0rd!123 | 한민수 | password
            minsu@example.com | password!             | 한민수 | password
            minsu@example.com | 12345678!             | 한민수 | password
            minsu@example.com | Passw0rd              | 한민수 | password
            minsu@example.com | Passw0rd!             | ''     | name
            """)
    @DisplayName("A1: 입력 형식이 틀리면 400 INVALID_INPUT과 필드 오류")
    void invalidSignup(String email, String password, String name, String field) throws Exception {
        signup(email, password, name)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[0].field").value(field));
    }

    @Test
    @DisplayName("A1: 본문이 JSON이 아니면 400 INVALID_INPUT")
    void malformedBody() throws Exception {
        mockMvc.perform(post("/api/v1/members").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("A2·A3: 로그인해 받은 토큰으로 내 정보를 조회한다")
    void loginAndGetMe() throws Exception {
        signup(EMAIL, PASSWORD, "한민수");

        String body = login(EMAIL, PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.accessToken");

        getMe("Bearer " + token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.name").value("한민수"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @ParameterizedTest
    @CsvSource({
            "minsu@example.com, Wrong0rd!",
            "nobody@example.com, Passw0rd!",
            "minsu@example.com, aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    })
    @DisplayName("A2: 비밀번호 틀림과 없는 이메일은 같은 401 AUTH_INVALID_CREDENTIALS")
    void invalidCredentials(String email, String password) throws Exception {
        signup(EMAIL, PASSWORD, "한민수");

        login(email, password)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("A3: 토큰이 없으면 401 AUTH_UNAUTHORIZED")
    void noToken() throws Exception {
        mockMvc.perform(get("/api/v1/members/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_UNAUTHORIZED"))
                .andExpect(jsonPath("$.instance").value("/api/v1/members/me"));
    }

    @Test
    @DisplayName("A3: 위조·만료·형식 오류 토큰은 401")
    void invalidToken() throws Exception {
        String forged = new JwtProvider(
                new JwtProperties("another-secret-key-for-forged-token-test", Duration.ofHours(1)),
                Clock.systemUTC()).issue(1L, Role.USER);
        String expired = new JwtProvider(
                jwtProperties,
                Clock.offset(Clock.systemUTC(), Duration.ofHours(-2))).issue(1L, Role.USER);

        for (String token : new String[] {forged, expired, "not-a-token", ""}) {
            getMe("Bearer " + token)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("AUTH_UNAUTHORIZED"));
        }
    }

    @Test
    @DisplayName("관리자 API: USER는 403 AUTH_FORBIDDEN, ADMIN은 권한 검사를 통과한다")
    void adminAuthorization() throws Exception {
        mockMvc.perform(get("/api/v1/admin/anything")
                        .header("Authorization", "Bearer " + jwtProvider.issue(1L, Role.USER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_FORBIDDEN"));

        // 아직 관리자 API가 없으므로, 권한 검사를 통과하면 404입니다.
        mockMvc.perform(get("/api/v1/admin/anything")
                        .header("Authorization", "Bearer " + jwtProvider.issue(1L, Role.ADMIN)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("JWT_SECRET이 없거나 32바이트보다 짧으면 시작에 실패한다")
    void missingSecret() {
        for (String secret : new String[] {"", "too-short"}) {
            assertThatThrownBy(() -> new JwtProvider(
                    new JwtProperties(secret, Duration.ofHours(1)), Clock.systemUTC()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("JWT_SECRET");
        }
    }

    private ResultActions signup(String email, String password, String name) throws Exception {
        return mockMvc.perform(post("/api/v1/members")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s", "name": "%s"}
                        """.formatted(email, password, name)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}
                        """.formatted(email, password)));
    }

    private ResultActions getMe(String authorization) throws Exception {
        return mockMvc.perform(get("/api/v1/members/me").header("Authorization", authorization));
    }
}
