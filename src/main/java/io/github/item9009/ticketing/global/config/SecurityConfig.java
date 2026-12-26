package io.github.item9009.ticketing.global.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.error.ErrorCode;
import io.github.item9009.ticketing.global.security.JwtAuthenticationFilter;
import io.github.item9009.ticketing.global.security.JwtProvider;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtProvider jwtProvider,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) throws Exception {
        return http
                // 쿠키를 쓰지 않고 헤더의 토큰으로 인증하므로 CSRF 방어와 세션이 필요 없습니다.
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/members", "/api/v1/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/performances", "/api/v1/performances/{id}",
                                "/api/v1/performances/{id}/schedules", "/api/v1/schedules/{id}/seats").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/prometheus", "/error").permitAll()
                        // API 문서 (#12). 문서만 공개되고, 각 API의 권한 검사는 그대로입니다.
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                // 필터 단계의 401/403도 GlobalExceptionHandler가 같은 형식으로 응답합니다.
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, e) -> resolver.resolveException(
                                request, response, null, new BusinessException(ErrorCode.AUTH_UNAUTHORIZED)))
                        .accessDeniedHandler((request, response, e) -> resolver.resolveException(
                                request, response, null, new BusinessException(ErrorCode.AUTH_FORBIDDEN))))
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    /** {bcrypt} 접두사를 붙여 저장해, 나중에 알고리즘을 바꿀 수 있게 합니다. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
