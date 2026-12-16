package io.github.item9009.ticketing.global.error;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 에러 응답 본문을 한 곳에서 만듭니다. (api-spec 1.5)
 * GlobalExceptionHandler와 ProblemErrorController가 같은 형식으로 응답하게 하기 위해서입니다.
 */
@Component
@RequiredArgsConstructor
public class ProblemDetailFactory {

    private final Clock clock;

    public ProblemDetail create(ErrorCode errorCode, String instance) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(errorCode.getStatus(), errorCode.getMessage());
        problem.setType(URI.create("about:blank"));
        problem.setInstance(toUri(instance));
        problem.setProperty("code", errorCode.name());
        // ADR-006: Asia/Seoul 기준, 오프셋 없이
        problem.setProperty("timestamp", LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS));
        return problem;
    }

    /** 방화벽이 거절한 URL처럼 URI로 바꿀 수 없는 경로면 instance를 빼고 응답합니다. 에러 응답 자체가 실패하면 안 되기 때문입니다. */
    private URI toUri(String instance) {
        try {
            return URI.create(instance);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
