package io.github.item9009.ticketing.performance.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import io.github.item9009.ticketing.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "performance")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Performance extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 200, nullable = false)
    private String title;

    @Column(length = 100, nullable = false)
    private String venueName;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    @Column(nullable = false)
    private int runningMinutes;

    @Column(nullable = false)
    private LocalDateTime bookingOpenAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private PerformanceStatus status;

    /** 새 공연은 항상 READY로 시작합니다. */
    @Builder
    private Performance(String title, String venueName, LocalDate startDate, LocalDate endDate,
                        int runningMinutes, LocalDateTime bookingOpenAt) {
        this.title = title;
        this.venueName = venueName;
        this.startDate = startDate;
        this.endDate = endDate;
        this.runningMinutes = runningMinutes;
        this.bookingOpenAt = bookingOpenAt;
        this.status = PerformanceStatus.READY;
    }

    /** P9: READY 공연은 사용자에게 보이지 않습니다. */
    public boolean isVisible() {
        return status != PerformanceStatus.READY;
    }
}
