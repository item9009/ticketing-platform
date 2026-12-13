package io.github.item9009.ticketing.performance.repository;

import java.util.Collection;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.performance.domain.PerformanceStatus;

public interface PerformanceRepository extends JpaRepository<Performance, Long> {

    Page<Performance> findByStatusIn(Collection<PerformanceStatus> statuses, Pageable pageable);
}
