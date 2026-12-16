package io.github.item9009.ticketing.global.error;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** docs/api-spec.md 4장의 에러 코드. 기능을 추가할 때 함께 늘립니다. */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했습니다."),
    AUTH_UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    AUTH_INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    AUTH_FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    MEMBER_EMAIL_DUPLICATED(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
    PERFORMANCE_NOT_FOUND(HttpStatus.NOT_FOUND, "공연을 찾을 수 없습니다."),
    SCHEDULE_NOT_FOUND(HttpStatus.NOT_FOUND, "회차를 찾을 수 없습니다."),
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "변경할 수 없는 상태입니다."),
    SCHEDULE_DUPLICATED(HttpStatus.CONFLICT, "같은 시작 일시의 회차가 이미 있습니다."),
    SCHEDULE_OUT_OF_PERIOD(HttpStatus.BAD_REQUEST, "회차 일시가 공연 기간을 벗어났습니다."),
    SEAT_GRADE_NOT_IN_PERFORMANCE(HttpStatus.BAD_REQUEST, "이 공연의 좌석 등급이 아닙니다."),
    SEAT_DUPLICATED(HttpStatus.BAD_REQUEST, "중복된 좌석이 있습니다."),
    PERFORMANCE_NOT_OPEN(HttpStatus.CONFLICT, "예매할 수 없는 공연입니다."),
    BOOKING_NOT_OPENED(HttpStatus.CONFLICT, "아직 예매가 시작되지 않았습니다."),
    BOOKING_CLOSED(HttpStatus.CONFLICT, "예매가 마감된 회차입니다."),
    SEAT_NOT_IN_SCHEDULE(HttpStatus.BAD_REQUEST, "이 회차의 좌석이 아닌 좌석이 포함되어 있습니다."),
    SEAT_ALREADY_RESERVED(HttpStatus.CONFLICT, "이미 예매된 좌석이 포함되어 있습니다."),
    RESERVATION_SEAT_COUNT_EXCEEDED(HttpStatus.BAD_REQUEST, "한 번에 최대 4석까지 예매할 수 있습니다."),
    RESERVATION_MEMBER_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "회차당 최대 4석까지 예매할 수 있습니다."),
    RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "예매 내역을 찾을 수 없습니다."),
    RESERVATION_ALREADY_CANCELLED(HttpStatus.CONFLICT, "이미 취소된 예매입니다."),
    CANCEL_PERIOD_EXPIRED(HttpStatus.CONFLICT, "취소 가능 기간이 지났습니다.");

    private final HttpStatus status;
    private final String message;
}
