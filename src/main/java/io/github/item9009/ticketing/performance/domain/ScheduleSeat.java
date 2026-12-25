package io.github.item9009.ticketing.performance.domain;

import io.github.item9009.ticketing.global.entity.BaseTimeEntity;
import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.error.ErrorCode;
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

    /**
     * 낙관적 락용 버전 (#41). JPA {@code @Version}을 쓰면 모든 방식의 UPDATE에 버전 조건이 붙어 락 없음·비관적 락과
     * 비교할 수 없어서, 낙관적 락 방식에서만 {@code ScheduleSeatRepository#reserveIfVersionMatches}로 비교·증가시킨다.
     * 엔티티를 저장할 때는 건드리지 않는다.
     */
    @Column(nullable = false, updatable = false)
    private long version;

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

    public boolean isAvailable() {
        return status == SeatStatus.AVAILABLE;
    }

    /**
     * 좌석을 예매 상태로 바꿉니다. 이 검사는 메모리에 읽어 온 상태만 보므로 동시 요청은 막지 못합니다.
     * 호출하는 쪽이 좌석 행을 잠그고 읽어야 합니다. (ADR-002, #40)
     */
    public void reserve() {
        if (!isAvailable()) {
            throw new BusinessException(ErrorCode.SEAT_ALREADY_RESERVED);
        }
        this.status = SeatStatus.RESERVED;
    }

    /** 예매 취소로 좌석을 되돌립니다. */
    public void release() {
        this.status = SeatStatus.AVAILABLE;
    }
}
