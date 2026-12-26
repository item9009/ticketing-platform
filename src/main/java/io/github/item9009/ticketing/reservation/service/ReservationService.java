package io.github.item9009.ticketing.reservation.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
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
import io.github.item9009.ticketing.member.repository.MemberRepository;
import io.github.item9009.ticketing.performance.domain.Schedule;
import io.github.item9009.ticketing.performance.domain.ScheduleSeat;
import io.github.item9009.ticketing.performance.repository.ScheduleRepository;
import io.github.item9009.ticketing.performance.repository.ScheduleSeatRepository;
import io.github.item9009.ticketing.reservation.domain.Reservation;
import io.github.item9009.ticketing.reservation.domain.ReservationSeat;
import io.github.item9009.ticketing.reservation.domain.ReservationStatus;
import io.github.item9009.ticketing.reservation.dto.ReservationDetailResponse;
import io.github.item9009.ticketing.reservation.dto.ReservationRequest;
import io.github.item9009.ticketing.reservation.dto.ReservationResponse;
import io.github.item9009.ticketing.reservation.dto.ReservationSummaryResponse;
import io.github.item9009.ticketing.reservation.repository.ReservationRepository;
import io.github.item9009.ticketing.reservation.repository.ReservationSeatRepository;
import io.github.item9009.ticketing.reservation.repository.ReservationSeatRepository.SeatCount;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReservationService {

    private static final int MAX_RESERVATION_NO_ATTEMPTS = 5;

    private final ReservationRepository reservationRepository;
    private final ReservationSeatRepository reservationSeatRepository;
    private final ScheduleRepository scheduleRepository;
    private final ScheduleSeatRepository scheduleSeatRepository;
    private final MemberRepository memberRepository;
    private final ReservationNoGenerator reservationNoGenerator;
    private final ReservationProperties properties;
    private final Clock clock;

    /** 응답의 좌석 순서. 락을 잡는 순서(id)와 별개로 구역·열·번호 순으로 보여준다. */
    private static final Comparator<ScheduleSeat> SEAT_ORDER = Comparator
            .comparing(ScheduleSeat::getSection)
            .thenComparingInt((ScheduleSeat seat) -> seat.getSeatRow().length())
            .thenComparing(ScheduleSeat::getSeatRow)
            .thenComparingInt(ScheduleSeat::getSeatNumber);

    /**
     * 검증 순서는 api-spec R1을 따릅니다 (싼 검증부터).
     * 동시성 제어는 {@code app.reservation.lock-strategy}로 고릅니다. {@code none}이면 좌석 상태 확인(8)과
     * 변경(9) 사이에 다른 요청이 끼어들어 같은 좌석이 두 번 예매될 수 있고 (ADR-002, #37, #45),
     * {@code pessimistic}이면 6번에서 좌석 행을 잠가 확인부터 변경·커밋까지를 한 요청씩 처리합니다. (#40)
     * {@code optimistic}이면 읽은 version과 같을 때만 좌석을 바꾸고, 다르면 다른 요청이 먼저 바꾼 것이므로
     * 재시도 없이 SEAT_ALREADY_RESERVED로 실패시킵니다. (#41)
     * {@code redis}이면 이 메서드를 부르기 전에 {@link ReservationFacade}가 좌석 락을 잡고, 이 메서드는 락 없는
     * {@code none}과 같은 쿼리를 보냅니다. 락은 이 트랜잭션이 커밋된 뒤에 풀립니다. (#43)
     */
    @Transactional
    public ReservationResponse reserve(Long memberId, ReservationRequest request) {
        List<Long> seatIds = request.scheduleSeatIds();
        // 1. P2 (빈 목록·중복은 Bean Validation이 이미 거절)
        if (seatIds.size() > Reservation.MAX_SEATS) {
            throw new BusinessException(ErrorCode.RESERVATION_SEAT_COUNT_EXCEEDED);
        }
        // 2. 회차 존재. READY 공연(P9)의 회차는 노출하지 않으므로 없는 것으로 봅니다.
        Schedule schedule = scheduleRepository.findWithPerformanceById(request.scheduleId())
                .filter(found -> found.getPerformance().isVisible())
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));
        // 3~5. P9 OPEN, P4 오픈 이후, P8 마감 전
        LocalDateTime now = LocalDateTime.now(clock);
        schedule.validateBookable(now);
        // 6. 좌석이 모두 이 회차 소속 (다른 회차·없는 좌석은 조회 결과에서 빠짐)
        List<ScheduleSeat> seats = findSeats(schedule.getId(), seatIds);
        if (seats.size() != seatIds.size()) {
            throw new BusinessException(ErrorCode.SEAT_NOT_IN_SCHEDULE);
        }
        // 7. P3 회차당 누적 4석
        long alreadyReserved = reservationSeatRepository.countConfirmedSeats(schedule.getId(), memberId);
        if (alreadyReserved + seatIds.size() > Reservation.MAX_SEATS) {
            throw new BusinessException(ErrorCode.RESERVATION_MEMBER_LIMIT_EXCEEDED);
        }
        // 8. P7 좌석이 모두 AVAILABLE
        if (!seats.stream().allMatch(ScheduleSeat::isAvailable)) {
            throw new BusinessException(ErrorCode.SEAT_ALREADY_RESERVED);
        }
        // 9. 좌석 상태 변경과 예매 저장을 같은 트랜잭션에서
        boolean optimistic = properties.lockStrategy() == ReservationProperties.LockStrategy.OPTIMISTIC;
        if (!optimistic) {
            seats.forEach(ScheduleSeat::reserve);
        }
        int totalPrice = seats.stream().mapToInt(seat -> seat.getSeatGrade().getPrice()).sum();
        Reservation reservation = reservationRepository.save(Reservation.confirm(
                newReservationNo(schedule.getStartAt().toLocalDate()),
                memberRepository.getReferenceById(memberId), schedule, totalPrice, now));
        List<ReservationSeat> reservationSeats = reservationSeatRepository.saveAll(
                seats.stream().map(seat -> ReservationSeat.of(reservation, seat)).toList());
        if (optimistic) {
            // 엔티티 변경은 커밋 때 INSERT 뒤에 UPDATE로 나가므로, 같은 위치에서 버전 조건 UPDATE를 한다.
            reserveWithVersionCheck(seats, now);
        }
        return ReservationResponse.of(reservation, reservationSeats);
    }

    /** 읽은 뒤 다른 요청이 좌석을 바꿨으면(0행) 예매를 실패시킨다. 재시도하지 않는다. 좌석은 id 순으로 갱신한다. (#41) */
    private void reserveWithVersionCheck(List<ScheduleSeat> seats, LocalDateTime now) {
        seats.stream().sorted(Comparator.comparing(ScheduleSeat::getId)).forEach(seat -> {
            if (scheduleSeatRepository.reserveIfVersionMatches(seat.getId(), seat.getVersion(), now) == 0) {
                throw new BusinessException(ErrorCode.SEAT_ALREADY_RESERVED);
            }
        });
    }

    private List<ScheduleSeat> findSeats(Long scheduleId, List<Long> seatIds) {
        return switch (properties.lockStrategy()) {
            // 낙관적 락도 읽을 때는 잠그지 않는다. 충돌은 UPDATE의 버전 비교로 알아낸다. (#41)
            // 분산락도 DB에서는 잠그지 않는다. 락은 트랜잭션 바깥에서 이미 잡혀 있다. (#43)
            case NONE, OPTIMISTIC, REDIS -> scheduleSeatRepository.findWithGradeByScheduleIdAndIdIn(scheduleId, seatIds);
            // 잠금은 id 순이라 응답용으로 다시 정렬한다. 등급(가격)은 지연 로딩으로 읽는다.
            case PESSIMISTIC -> scheduleSeatRepository.findForUpdateByScheduleIdAndIdIn(scheduleId, seatIds).stream()
                    .sorted(SEAT_ORDER)
                    .toList();
        };
    }

    public PageResponse<ReservationSummaryResponse> getMyReservations(
            Long memberId, ReservationStatus status, Pageable pageable) {
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        // 정렬은 예매일시 최신순 고정 (api-spec R2). 같은 시각이면 id로 순서를 고정합니다.
        Pageable latestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<Reservation> page = reservationRepository.findPageByMember(memberId, status, latestFirst);
        Map<Long, Long> seatCounts = reservationSeatRepository
                .countByReservationIds(page.map(Reservation::getId).getContent()).stream()
                .collect(Collectors.toMap(SeatCount::getReservationId, SeatCount::getSeatCount));
        LocalDateTime now = LocalDateTime.now(clock);

        return PageResponse.of(page, page.getContent().stream()
                .map(r -> ReservationSummaryResponse.of(r, seatCounts.getOrDefault(r.getId(), 0L), now))
                .toList());
    }

    public ReservationDetailResponse getReservation(Long memberId, String reservationNo) {
        Reservation reservation = findOwned(memberId, reservationNo);
        return ReservationDetailResponse.of(reservation,
                reservationSeatRepository.findWithSeatByReservationId(reservation.getId()), LocalDateTime.now(clock));
    }

    /** 예매 상태 변경과 좌석 복구를 같은 트랜잭션에서 처리합니다. (api-spec R4) */
    @Transactional
    public ReservationDetailResponse cancel(Long memberId, String reservationNo) {
        Reservation reservation = findOwned(memberId, reservationNo);
        LocalDateTime now = LocalDateTime.now(clock);
        reservation.cancel(now);
        List<ReservationSeat> seats = reservationSeatRepository.findWithSeatByReservationId(reservation.getId());
        seats.forEach(seat -> seat.getScheduleSeat().release());
        return ReservationDetailResponse.of(reservation, seats, now);
    }

    private Reservation findOwned(Long memberId, String reservationNo) {
        return reservationRepository.findOwned(reservationNo, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESERVATION_NOT_FOUND));
    }

    /** UNIQUE 충돌 시 다시 만듭니다. 32^6(약 10억) 가지라 실제로 재시도할 일은 드뭅니다. */
    private String newReservationNo(LocalDate scheduleDate) {
        for (int attempt = 0; attempt < MAX_RESERVATION_NO_ATTEMPTS; attempt++) {
            String reservationNo = reservationNoGenerator.generate(scheduleDate);
            if (!reservationRepository.existsByReservationNo(reservationNo)) {
                return reservationNo;
            }
        }
        throw new IllegalStateException("예매번호를 만들지 못했습니다.");
    }
}
