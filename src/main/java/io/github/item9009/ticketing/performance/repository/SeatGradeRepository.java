package io.github.item9009.ticketing.performance.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import io.github.item9009.ticketing.performance.domain.SeatGrade;

public interface SeatGradeRepository extends JpaRepository<SeatGrade, Long> {

    List<SeatGrade> findByPerformanceIdOrderById(Long performanceId);

    /** 목록의 최저가를 공연마다 따로 조회하지 않고 한 번에 가져옵니다. */
    @Query("""
            select g.performance.id as performanceId, min(g.price) as minPrice
            from SeatGrade g
            where g.performance.id in :performanceIds
            group by g.performance.id
            """)
    List<MinPrice> findMinPrices(Collection<Long> performanceIds);

    interface MinPrice {
        Long getPerformanceId();

        Integer getMinPrice();
    }
}
