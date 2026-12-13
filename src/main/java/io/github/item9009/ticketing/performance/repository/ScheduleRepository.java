package io.github.item9009.ticketing.performance.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import io.github.item9009.ticketing.performance.domain.Schedule;

public interface ScheduleRepository extends JpaRepository<Schedule, Long> {

    List<Schedule> findByPerformanceIdOrderByStartAt(Long performanceId);

    @Query("select s from Schedule s join fetch s.performance where s.id = :id")
    Optional<Schedule> findWithPerformanceById(Long id);
}
