package io.github.item9009.ticketing.performance.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.error.ErrorCode;
import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.performance.domain.PerformanceStatus;
import io.github.item9009.ticketing.performance.domain.Schedule;
import io.github.item9009.ticketing.performance.domain.ScheduleSeat;
import io.github.item9009.ticketing.performance.domain.SeatGrade;
import io.github.item9009.ticketing.performance.dto.PerformanceCreateRequest;
import io.github.item9009.ticketing.performance.dto.PerformanceDetailResponse;
import io.github.item9009.ticketing.performance.dto.ScheduleCreateRequest;
import io.github.item9009.ticketing.performance.dto.ScheduleCreateRequest.SeatRange;
import io.github.item9009.ticketing.performance.dto.ScheduleCreateResponse;
import io.github.item9009.ticketing.performance.repository.PerformanceRepository;
import io.github.item9009.ticketing.performance.repository.ScheduleRepository;
import io.github.item9009.ticketing.performance.repository.ScheduleSeatRepository;
import io.github.item9009.ticketing.performance.repository.SeatGradeRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminPerformanceService {

    /** 요청 하나로 만들 수 있는 좌석 수. 범위 입력 실수로 메모리를 다 쓰지 않게 막습니다. */
    private static final long MAX_SEATS = 10_000;

    private final PerformanceRepository performanceRepository;
    private final SeatGradeRepository seatGradeRepository;
    private final ScheduleRepository scheduleRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;

    public PerformanceDetailResponse createPerformance(PerformanceCreateRequest request) {
        if (request.endDate().isBefore(request.startDate())
                || request.bookingOpenAt().isAfter(request.startDate().atStartOfDay())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        Performance performance = performanceRepository.save(Performance.builder()
                .title(request.title())
                .venueName(request.venueName())
                .startDate(request.startDate())
                .endDate(request.endDate())
                .runningMinutes(request.runningMinutes())
                .bookingOpenAt(request.bookingOpenAt())
                .build());
        try {
            // 등급 이름 중복은 DB 콜레이션(대소문자 무시) 기준이라 UNIQUE 제약으로 판단합니다.
            List<SeatGrade> grades = seatGradeRepository.saveAllAndFlush(request.seatGrades().stream()
                    .map(grade -> SeatGrade.of(performance, grade.name(), grade.price()))
                    .toList());
            return PerformanceDetailResponse.of(performance, grades);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }

    public PerformanceDetailResponse changeStatus(Long performanceId, PerformanceStatus status) {
        Performance performance = findPerformance(performanceId);
        performance.changeStatus(status);
        return PerformanceDetailResponse.of(
                performance, seatGradeRepository.findByPerformanceIdOrderById(performanceId));
    }

    /** ADR-001: 회차를 만들면서 회차별 좌석을 함께 만듭니다. */
    public ScheduleCreateResponse createSchedule(Long performanceId, ScheduleCreateRequest request) {
        Performance performance = findPerformance(performanceId);
        if (!performance.isInPeriod(request.startAt())) {
            throw new BusinessException(ErrorCode.SCHEDULE_OUT_OF_PERIOD);
        }
        validateSeatCount(request.seatLayout());
        Map<String, SeatGrade> grades = seatGradeRepository.findByPerformanceIdOrderById(performanceId).stream()
                .collect(Collectors.toMap(SeatGrade::getName, Function.identity()));

        Schedule schedule = Schedule.of(performance, request.startAt());
        List<ScheduleSeat> seats = createSeats(schedule, grades, request.seatLayout());
        try {
            scheduleRepository.saveAndFlush(schedule);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.SCHEDULE_DUPLICATED);
        }
        try {
            scheduleSeatRepository.saveAll(seats);
        } catch (DataIntegrityViolationException e) {
            // 전각 문자처럼 DB 콜레이션만 같다고 보는 값은 UNIQUE 제약에서 걸립니다.
            throw new BusinessException(ErrorCode.SEAT_DUPLICATED);
        }
        return new ScheduleCreateResponse(schedule.getId(), schedule.getStartAt(), seats.size());
    }

    private void validateSeatCount(List<SeatRange> layout) {
        long total = 0;
        for (SeatRange range : layout) {
            if (range.seatNumberTo() < range.seatNumberFrom()) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }
            total += (long) range.seatNumberTo() - range.seatNumberFrom() + 1;
        }
        if (total > MAX_SEATS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }

    private List<ScheduleSeat> createSeats(Schedule schedule, Map<String, SeatGrade> grades, List<SeatRange> layout) {
        List<ScheduleSeat> seats = new ArrayList<>();
        Set<List<Object>> positions = new HashSet<>();
        for (SeatRange range : layout) {
            SeatGrade grade = grades.get(range.gradeName());
            if (grade == null) {
                throw new BusinessException(ErrorCode.SEAT_GRADE_NOT_IN_PERFORMANCE);
            }
            for (int i = 0, count = range.seatNumberTo() - range.seatNumberFrom() + 1; i < count; i++) {
                int number = range.seatNumberFrom() + i;
                // 대소문자만 다른 좌석은 저장 전에 거릅니다. 최종 판단은 DB UNIQUE 제약이 합니다.
                List<Object> position = List.of(range.section().toLowerCase(Locale.ROOT),
                        range.seatRow().toLowerCase(Locale.ROOT), number);
                if (!positions.add(position)) {
                    throw new BusinessException(ErrorCode.SEAT_DUPLICATED);
                }
                seats.add(ScheduleSeat.of(schedule, grade, range.section(), range.seatRow(), number));
            }
        }
        return seats;
    }

    private Performance findPerformance(Long performanceId) {
        return performanceRepository.findById(performanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERFORMANCE_NOT_FOUND));
    }
}
