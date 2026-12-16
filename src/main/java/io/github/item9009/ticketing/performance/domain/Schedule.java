package io.github.item9009.ticketing.performance.domain;

import java.time.LocalDateTime;

import io.github.item9009.ticketing.global.entity.BaseTimeEntity;
import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "schedule")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Schedule extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "performance_id", nullable = false)
    private Performance performance;

    @Column(nullable = false)
    private LocalDateTime startAt;

    private Schedule(Performance performance, LocalDateTime startAt) {
        this.performance = performance;
        this.startAt = startAt;
    }

    public static Schedule of(Performance performance, LocalDateTime startAt) {
        return new Schedule(performance, startAt);
    }

    /** P9(공연 OPEN), P4(오픈 시각 이후), P8(시작 1시간 전보다 이전)을 모두 만족해야 합니다. */
    public boolean isBookable(LocalDateTime now) {
        return bookingRejection(now) == null;
    }

    /** 예매할 수 없으면 이유에 맞는 예외를 던집니다. 검사 순서는 api-spec R1을 따릅니다. */
    public void validateBookable(LocalDateTime now) {
        ErrorCode rejection = bookingRejection(now);
        if (rejection != null) {
            throw new BusinessException(rejection);
        }
    }

    /** P6: 회차 시작 24시간 전보다 이전이어야 취소할 수 있습니다. */
    public boolean isCancellable(LocalDateTime now) {
        return now.isBefore(startAt.minusHours(24));
    }

    private ErrorCode bookingRejection(LocalDateTime now) {
        if (performance.getStatus() != PerformanceStatus.OPEN) {
            return ErrorCode.PERFORMANCE_NOT_OPEN;
        }
        if (now.isBefore(performance.getBookingOpenAt())) {
            return ErrorCode.BOOKING_NOT_OPENED;
        }
        if (!now.isBefore(startAt.minusHours(1))) {
            return ErrorCode.BOOKING_CLOSED;
        }
        return null;
    }
}
