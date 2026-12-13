package io.github.item9009.ticketing.performance.domain;

import java.time.LocalDateTime;

import io.github.item9009.ticketing.global.entity.BaseTimeEntity;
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
        return performance.getStatus() == PerformanceStatus.OPEN
                && !now.isBefore(performance.getBookingOpenAt())
                && now.isBefore(startAt.minusHours(1));
    }
}
