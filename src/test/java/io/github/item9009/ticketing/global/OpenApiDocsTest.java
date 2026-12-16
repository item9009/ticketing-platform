package io.github.item9009.ticketing.global;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import io.github.item9009.ticketing.TestcontainersConfiguration;

/** #12: Swagger UI와 OpenAPI 문서가 토큰 없이 열리고, 명세(docs/api-spec.md)와 같은 번호·권한으로 보이는지 확인합니다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiDocsTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    @DisplayName("#12: OpenAPI 문서는 토큰 없이 조회되고 JWT Bearer 보안 스키마를 가진다")
    void apiDocsArePublic() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("공연·팝업 티켓 예매 API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"));
    }

    @Test
    @DisplayName("#12: Swagger UI는 토큰 없이 열린다")
    void swaggerUiIsPublic() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/swagger-ui/index.html")));
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("#12: 로그인이 필요한 API만 Bearer 보안 요구가 붙는다")
    void securityRequirementMatchesAuthorization() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                // 공개 API (명세 1.3 "공개")
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/performances'].get.security").doesNotExist())
                // USER·ADMIN API
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].get.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/v1/reservations'].post.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/performances'].post.security[0].bearerAuth").exists());
    }

    @Test
    @DisplayName("#12: 요약에 명세의 API 번호가 붙고, 인증 객체·페이지 객체는 실제 요청 파라미터로 보인다")
    void operationsFollowApiSpec() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.summary").value("A1. 회원가입"))
                .andExpect(jsonPath("$.paths['/api/v1/reservations/{reservationNo}/cancel'].post.summary")
                        .value("R4. 예매 취소"))
                // @AuthenticationPrincipal LoginMember는 요청 파라미터가 아니다
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].get.parameters").doesNotExist())
                // Pageable은 page·size·sort 쿼리 파라미터로 펼친다
                .andExpect(jsonPath("$.paths['/api/v1/performances'].get.parameters[*].name")
                        .value(hasItems("status", "page", "size", "sort")))
                // 에러 응답용 컨트롤러(/error)는 문서에 넣지 않는다
                .andExpect(jsonPath("$.paths['/error']").doesNotExist());
    }
}
