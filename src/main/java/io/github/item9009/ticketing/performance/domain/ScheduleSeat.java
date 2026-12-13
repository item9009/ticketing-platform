package io.github.item9009.ticketing.performance.domain;

import io.github.item9009.ticketing.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "schedule_seat")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ScheduleSeat extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private Schedule schedule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seat_grade_id", nullable = false)
    private SeatGrade seatGrade;

    @Column(length = 20, nullable = false)
    private String section;

    @Column(length = 10, nullable = false)
    private String seatRow;

    @Column(nullable = false)
    private int seatNumber;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private SeatStatus status;

    private ScheduleSeat(Schedule schedule, SeatGrade seatGrade, String section, String seatRow, int seatNumber) {
        this.schedule = schedule;
        this.seatGrade = seatGrade;
        this.section = section;
        this.seatRow = seatRow;
        this.seatNumber = seatNumber;
        this.status = SeatStatus.AVAILABLE;
    }

    public static ScheduleSeat of(Schedule schedule, SeatGrade seatGrade, String section, String seatRow, int seatNumber) {
        return new ScheduleSeat(schedule, seatGrade, section, seatRow, seatNumber);
    }
}
