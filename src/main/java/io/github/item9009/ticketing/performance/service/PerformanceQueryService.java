package io.github.item9009.ticketing.performance.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.error.ErrorCode;
import io.github.item9009.ticketing.global.util.PageResponse;
import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.performance.domain.PerformanceStatus;
import io.github.item9009.ticketing.performance.domain.Schedule;
import io.github.item9009.ticketing.performance.domain.SeatGrade;
import io.github.item9009.ticketing.performance.domain.SeatStatus;
import io.github.item9009.ticketing.performance.dto.PerformanceDetailResponse;
import io.github.item9009.ticketing.performance.dto.PerformanceSummaryResponse;
import io.github.item9009.ticketing.performance.dto.ScheduleResponse;
import io.github.item9009.ticketing.performance.dto.ScheduleSeatsResponse;
import io.github.item9009.ticketing.performance.repository.PerformanceRepository;
import io.github.item9009.ticketing.performance.repository.ScheduleRepository;
import io.github.item9009.ticketing.performance.repository.ScheduleSeatRepository;
import io.github.item9009.ticketing.performance.repository.ScheduleSeatRepository.SeatCount;
import io.github.item9009.ticketing.performance.repository.SeatGradeRepository;
import io.github.item9009.ticketing.performance.repository.SeatGradeRepository.MinPrice;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PerformanceQueryService {

    private static final Set<String> SORTABLE = Set.of("bookingOpenAt", "startDate", "title");

    private final PerformanceRepository performanceRepository;
    private final SeatGradeRepository seatGradeRepository;
    private final ScheduleRepository scheduleRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;
    private final Clock clock;

    public PageResponse<PerformanceSummaryResponse> getPerformances(PerformanceStatus status, Pageable pageable) {
        // ignorecase는 날짜 필드에 쓸 수 없고, int 범위를 넘는 offset은 조회할 수 없어 500이 되므로 미리 거절합니다.
        if (status == PerformanceStatus.READY
                || pageable.getOffset() > Integer.MAX_VALUE
                || pageable.getSort().stream()
                        .anyMatch(order -> order.isIgnoreCase() || !SORTABLE.contains(order.getProperty()))) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        Set<PerformanceStatus> statuses = status == null
                ? EnumSet.of(PerformanceStatus.OPEN, PerformanceStatus.CLOSED)
                : EnumSet.of(status);
        // 정렬 값이 같은 공연이 페이지 경계에서 중복·누락되지 않도록 id를 덧붙입니다.
        Pageable stable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                pageable.getSort().and(Sort.by("id")));

        Page<Performance> page = performanceRepository.findByStatusIn(statuses, stable);
        Map<Long, Integer> minPrices = seatGradeRepository
                .findMinPrices(page.map(Performance::getId).getContent()).stream()
                .collect(Collectors.toMap(MinPrice::getPerformanceId, MinPrice::getMinPrice));

        return PageResponse.of(page, page.getContent().stream()
                .map(p -> PerformanceSummaryResponse.of(p, minPrices.get(p.getId())))
                .toList());
    }

    public PerformanceDetailResponse getPerformance(Long performanceId) {
        Performance performance = findVisiblePerformance(performanceId);
        return PerformanceDetailResponse.of(
                performance, seatGradeRepository.findByPerformanceIdOrderById(performanceId));
    }

    public List<ScheduleResponse> getSchedules(Long performanceId) {
        findVisiblePerformance(performanceId);
        List<Schedule> schedules = scheduleRepository.findByPerformanceIdOrderByStartAt(performanceId);
        Map<Long, SeatCount> counts = scheduleSeatRepository
                .countByScheduleIds(schedules.stream().map(Schedule::getId).toList()).stream()
                .collect(Collectors.toMap(SeatCount::getScheduleId, Function.identity()));
        LocalDateTime now = LocalDateTime.now(clock);

        return schedules.stream()
                .map(schedule -> {
                    SeatCount count = counts.get(schedule.getId());
                    return new ScheduleResponse(schedule.getId(), schedule.getStartAt(),
                            count == null ? 0 : count.getTotalSeats(),
                            count == null ? 0 : count.getRemainingSeats(),
                            schedule.isBookable(now));
                })
                .toList();
    }

    public ScheduleSeatsResponse getSeats(Long scheduleId) {
        Schedule schedule = scheduleRepository.findWithPerformanceById(scheduleId)
                .filter(found -> found.getPerformance().isVisible())
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));
        Long performanceId = schedule.getPerformance().getId();
        List<ScheduleSeatsResponse.Seat> seats = scheduleSeatRepository.findSeats(scheduleId);

        return new ScheduleSeatsResponse(scheduleId, performanceId, schedule.getStartAt(),
                gradeSummaries(seatGradeRepository.findByPerformanceIdOrderById(performanceId), seats), seats);
    }

    /** 좌석을 이미 모두 읽었으므로 등급별 개수는 쿼리를 더 보내지 않고 계산합니다. */
    private List<ScheduleSeatsResponse.Grade> gradeSummaries(
            List<SeatGrade> grades, List<ScheduleSeatsResponse.Seat> seats) {
        Map<Long, Long> total = seats.stream().collect(
                Collectors.groupingBy(ScheduleSeatsResponse.Seat::seatGradeId, Collectors.counting()));
        Map<Long, Long> remaining = seats.stream()
                .filter(seat -> seat.status() == SeatStatus.AVAILABLE)
                .collect(Collectors.groupingBy(ScheduleSeatsResponse.Seat::seatGradeId, Collectors.counting()));
        return grades.stream()
                .map(g -> new ScheduleSeatsResponse.Grade(g.getId(), g.getName(), g.getPrice(),
                        total.getOrDefault(g.getId(), 0L), remaining.getOrDefault(g.getId(), 0L)))
                .toList();
    }

    private Performance findVisiblePerformance(Long performanceId) {
        return performanceRepository.findById(performanceId)
                .filter(Performance::isVisible)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));
    }
}
