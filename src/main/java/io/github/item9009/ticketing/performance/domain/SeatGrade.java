package io.github.item9009.ticketing.performance.domain;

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
@Table(name = "seat_grade")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SeatGrade extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "performance_id", nullable = false)
    private Performance performance;

    @Column(length = 20, nullable = false)
    private String name;

    @Column(nullable = false)
    private int price;

    private SeatGrade(Performance performance, String name, int price) {
        this.performance = performance;
        this.name = name;
        this.price = price;
    }

    public static SeatGrade of(Performance performance, String name, int price) {
        return new SeatGrade(performance, name, price);
    }
}
