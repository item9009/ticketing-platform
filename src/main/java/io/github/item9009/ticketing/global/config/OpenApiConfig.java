package io.github.item9009.ticketing.global.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;

/**
 * Swagger UI(/swagger-ui.html)와 OpenAPI 문서(/v3/api-docs) 설정 (#12).
 * 정책·에러 코드의 기준 문서는 docs/api-spec.md이고, 이 문서는 실제 코드에서 생성된 엔드포인트·스키마를 보여줍니다.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    /** 로그인이 필요한 API에 붙이는 보안 스키마 이름 (@SecurityRequirement(name = BEARER_AUTH)) */
    public static final String BEARER_AUTH = "bearerAuth";

    @Bean
    OpenAPI ticketingOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("공연·팝업 티켓 예매 API")
                        .version("v1")
                        .description("""
                                1개월차 모놀리식 MVP API입니다. 정책(P1~P9), 에러 코드, 상세 규칙은 저장소의 docs/api-spec.md를 기준으로 합니다.

                                - 로그인(A2)으로 받은 accessToken을 오른쪽 위 **Authorize**에 넣으면 자물쇠 표시된 API를 호출할 수 있습니다.
                                - 에러는 RFC 9457 Problem Details 형식에 `code` 필드를 더해 응답합니다.
                                - 예매는 내부 id 대신 reservationNo로만 다룹니다 (ADR-007).
                                """))
                // Swagger UI의 그룹 순서를 명세(docs/api-spec.md 2장)와 맞춥니다.
                .tags(List.of(
                        new Tag().name("회원·인증").description("A1~A3"),
                        new Tag().name("공연 조회").description("P1~P4 · 공개"),
                        new Tag().name("예매").description("R1~R4 · USER"),
                        new Tag().name("관리자").description("M1~M3 · ADMIN")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("A2 로그인 응답의 accessToken (유효 1시간)")));
    }
}
