package io.github.item9009.ticketing.global.error;

import java.util.List;

import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 컨트롤러까지 온 요청의 에러 응답을 RFC 9457 Problem Details + code 형식으로 통일합니다. (api-spec 1.5)
 * 컨트롤러에 닿기 전에 난 에러(필터, 방화벽 등)는 {@link ProblemErrorController}가 같은 형식으로 응답합니다.
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private final ProblemDetailFactory problemDetailFactory;

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ProblemDetail> handleBusiness(BusinessException e, HttpServletRequest request) {
        ErrorCode errorCode = e.getErrorCode();
        return ResponseEntity.status(errorCode.getStatus())
                .body(problemDetailFactory.create(errorCode, request.getRequestURI()));
    }

    /**
     * 좌석 락을 기다리다 시간이 지났거나(1205) 교착으로 롤백된(1213) 요청. 다시 시도하면 성공할 수 있어
     * 서버 오류가 아니라 409로 알린다. (api-spec SEAT_BUSY)
     */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> handleLockFailure(PessimisticLockingFailureException e, HttpServletRequest request) {
        log.warn("좌석 락을 얻지 못했습니다: {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(ErrorCode.SEAT_BUSY.getStatus())
                .body(problemDetailFactory.create(ErrorCode.SEAT_BUSY, request.getRequestURI()));
    }

    /** 예상하지 못한 예외. 내부 메시지는 로그에만 남기고 응답에는 넣지 않습니다. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception e, HttpServletRequest request) {
        log.error("처리하지 못한 예외", e);
        return ResponseEntity.internalServerError()
                .body(problemDetailFactory.create(ErrorCode.INTERNAL_ERROR, request.getRequestURI()));
    }

    /** 입력 검증 실패는 필드별 오류를 함께 내려줍니다. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = problemDetailFactory.create(ErrorCode.INVALID_INPUT, requestUri(request));
        List<FieldReason> errors = e.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldReason(error.getField(), error.getDefaultMessage()))
                .toList();
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(problem);
    }

    /**
     * 그 밖에 Spring MVC가 처리하는 예외 (JSON 형식 오류, 타입 불일치, 없는 URL, 지원하지 않는 메서드 등).
     * 상태 코드에 맞는 에러 코드로 바꾸고, Spring의 영문 메시지 대신 명세의 문장을 씁니다.
     * Allow 같은 헤더는 그대로 둡니다.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        ErrorCode errorCode = ErrorCode.fromStatus(statusCode.value());
        if (errorCode.getStatus().is5xxServerError()) {
            log.error("처리하지 못한 예외", e);
        }
        return ResponseEntity.status(errorCode.getStatus())
                .headers(headers)
                .body(problemDetailFactory.create(errorCode, requestUri(request)));
    }

    private String requestUri(WebRequest request) {
        return ((ServletWebRequest) request).getRequest().getRequestURI();
    }

    record FieldReason(String field, String reason) {
    }
}
