package io.github.item9009.ticketing.reservation.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import io.github.item9009.ticketing.reservation.domain.Reservation;
import io.github.item9009.ticketing.reservation.dto.ReservationRequest;
import io.github.item9009.ticketing.reservation.dto.ReservationResponse;
import io.github.item9009.ticketing.reservation.lock.SeatLock;
import lombok.RequiredArgsConstructor;

/**
 * 예매 진입점. {@code redis} 방식이면 트랜잭션 <b>바깥</b>에서 좌석 락을 잡고 {@link ReservationService#reserve}를
 * 호출한다. 락이 트랜잭션 안에 있으면 커밋 전에 락이 풀려, 다음 요청이 커밋 전의 좌석 상태를 읽을 수 있기 때문이다. (#43)
 * 이 클래스는 {@code @Transactional}이 아니다. 다른 방식은 그대로 서비스에 위임한다.
 */
@Service
@RequiredArgsConstructor
public class ReservationFacade {

    private final ReservationService reservationService;
    private final ReservationProperties properties;
    /** redis 방식일 때만 빈이 있다. 그 외에는 Redis 없이 뜬다. */
    private final ObjectProvider<SeatLock> seatLock;

    public ReservationResponse reserve(Long memberId, ReservationRequest request) {
        SeatLock lock = properties.lockStrategy() == ReservationProperties.LockStrategy.REDIS
                ? seatLock.getObject() : null;
        // 좌석이 너무 많은 요청(P2 위반)은 서비스가 거절한다. 그런 요청 때문에 락을 많이 잡지 않는다.
        if (lock == null || request.scheduleSeatIds().size() > Reservation.MAX_SEATS) {
            return reservationService.reserve(memberId, request);
        }
        return lock.executeWithLocks(request.scheduleSeatIds(), () -> reservationService.reserve(memberId, request));
    }
}
