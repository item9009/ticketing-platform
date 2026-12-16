package io.github.item9009.ticketing.global.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jayway.jsonpath.JsonPath;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.global.security.JwtProvider;
import io.github.item9009.ticketing.member.domain.Role;

/**
 * api-spec 1.5: 어떤 경로로 난 에러든 Problem Details + code 형식으로 응답하는지 확인합니다.
 * 컨트롤러 밖에서 난 에러(/error)는 MockMvc로 재현되지 않아 실제 서버를 띄웁니다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, ErrorResponseTest.FailingController.class})
class ErrorResponseTest {

    /** ADR-006: 오프셋(Z, +09:00) 없는 Asia/Seoul 시각 */
    private static final String LOCAL_DATE_TIME = "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,3})?";

    @RestController
    static class FailingController {

        @GetMapping("/api/v1/test/unexpected")
        String unexpected() {
            throw new IllegalStateException("내부 비밀 메시지 SELECT * FROM member");
        }
    }

    private final HttpClient client = HttpClient.newHttpClient();

    @LocalServerPort
    int port;

    @Autowired
    JwtProvider jwtProvider;

    @Test
    @DisplayName("비즈니스 예외는 type·title·status·detail·instance·code·timestamp를 모두 담는다")
    void businessException() throws Exception {
        HttpResponse<String> response = send("GET", "/api/v1/performances/999999", Map.of());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        Map<String, Object> body = JsonPath.read(response.body(), "$");
        assertThat(body).containsEntry("type", "about:blank")
                .containsEntry("title", "Not Found")
                .containsEntry("status", 404)
                .containsEntry("detail", "공연을 찾을 수 없습니다.")
                .containsEntry("instance", "/api/v1/performances/999999")
                .containsEntry("code", "PERFORMANCE_NOT_FOUND");
        assertThat((String) body.get("timestamp")).matches(LOCAL_DATE_TIME);
    }

    @Test
    @DisplayName("없는 URL은 404 API_NOT_FOUND")
    void notFound() throws Exception {
        HttpResponse<String> response = send("GET", "/api/v1/nope", Map.of("Authorization", userToken()));

        assertProblem(response, 404, "API_NOT_FOUND", "요청한 API를 찾을 수 없습니다.");
        assertThat(JsonPath.<String>read(response.body(), "$.instance")).isEqualTo("/api/v1/nope");
    }

    @Test
    @DisplayName("지원하지 않는 메서드는 405 METHOD_NOT_ALLOWED와 Allow 헤더")
    void methodNotAllowed() throws Exception {
        HttpResponse<String> response = send("DELETE", "/api/v1/performances/1", Map.of("Authorization", userToken()));

        assertProblem(response, 405, "METHOD_NOT_ALLOWED", "지원하지 않는 HTTP 메서드입니다.");
        assertThat(response.headers().firstValue("Allow")).hasValueSatisfying(allow -> assertThat(allow).contains("GET"));
    }

    @Test
    @DisplayName("JSON이 아닌 Content-Type은 415 UNSUPPORTED_MEDIA_TYPE")
    void unsupportedMediaType() throws Exception {
        HttpResponse<String> response = send("POST", "/api/v1/auth/login", Map.of("Content-Type", "text/plain"));

        assertProblem(response, 415, "UNSUPPORTED_MEDIA_TYPE", "지원하지 않는 Content-Type입니다.");
    }

    @Test
    @DisplayName("예상하지 못한 예외는 500 INTERNAL_ERROR이고 내부 메시지를 노출하지 않는다")
    void unexpectedException() throws Exception {
        HttpResponse<String> response = send("GET", "/api/v1/test/unexpected", Map.of("Authorization", userToken()));

        assertProblem(response, 500, "INTERNAL_ERROR", "일시적인 오류가 발생했습니다.");
        assertThat(response.body()).doesNotContain("비밀", "SELECT", "IllegalStateException", "trace");
    }

    @Test
    @DisplayName("컨트롤러에 닿기 전에 거절된 요청(방화벽)도 같은 형식으로 400 INVALID_INPUT")
    void rejectedBeforeController() throws Exception {
        HttpResponse<String> response = send("GET", "/api/v1/performances;jsessionid=1", Map.of());

        assertProblem(response, 400, "INVALID_INPUT", "입력값이 올바르지 않습니다.");
        assertThat(JsonPath.<String>read(response.body(), "$.instance")).startsWith("/api/v1/performances");
        assertThat(response.body()).doesNotContain("\"error\"", "\"path\"");
    }

    @Test
    @DisplayName("/error를 직접 호출해도 Problem Details 형식으로 응답한다")
    void errorPathDirectly() throws Exception {
        HttpResponse<String> response = send("GET", "/error", Map.of());

        assertProblem(response, 500, "INTERNAL_ERROR", "일시적인 오류가 발생했습니다.");
    }

    private void assertProblem(HttpResponse<String> response, int status, String code, String detail) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        assertThat(JsonPath.<Integer>read(response.body(), "$.status")).isEqualTo(status);
        assertThat(JsonPath.<String>read(response.body(), "$.code")).isEqualTo(code);
        assertThat(JsonPath.<String>read(response.body(), "$.detail")).isEqualTo(detail);
        assertThat(JsonPath.<String>read(response.body(), "$.timestamp")).matches(LOCAL_DATE_TIME);
    }

    private HttpResponse<String> send(String method, String path, Map<String, String> headers) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.ofString("{}"));
        headers.forEach(builder::header);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String userToken() {
        return "Bearer " + jwtProvider.issue(1L, Role.USER);
    }
}
