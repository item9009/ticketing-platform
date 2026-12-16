package io.github.item9009.ticketing.global.error;

import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 컨트롤러에 닿기 전에 난 에러를 서블릿 컨테이너가 /error로 넘기면 여기서 응답합니다.
 * (예: Spring Security 방화벽이 거절한 URL, 필터에서 난 예외)
 * Spring Boot 기본 BasicErrorController는 Problem Details 형식이 아니고 시각도 UTC라 대신합니다.
 */
@Slf4j
@Hidden
@RestController
@RequiredArgsConstructor
public class ProblemErrorController implements ErrorController {

    private final ProblemDetailFactory problemDetailFactory;

    @RequestMapping("${server.error.path:/error}")
    ResponseEntity<ProblemDetail> error(HttpServletRequest request) {
        ErrorCode errorCode = ErrorCode.fromStatus(
                request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) instanceof Integer status ? status : 500);
        if (errorCode.getStatus().is5xxServerError()) {
            log.error("컨트롤러 밖에서 난 예외", (Throwable) request.getAttribute(RequestDispatcher.ERROR_EXCEPTION));
        }
        String instance = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String uri
                ? uri : request.getRequestURI();
        return ResponseEntity.status(errorCode.getStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problemDetailFactory.create(errorCode, instance));
    }
}
