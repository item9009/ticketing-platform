package io.github.item9009.ticketing.reservation.lock;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import io.github.item9009.ticketing.global.error.BusinessException;
import io.github.item9009.ticketing.global.error.ErrorCode;
import io.github.item9009.ticketing.reservation.service.ReservationProperties;
import lombok.RequiredArgsConstructor;

/**
 * 좌석 단위 Redis 분산락 (#43). 좌석마다 키 하나를 두고, 예매할 좌석 전부를 잡은 동안에만 작업을 실행한다.
 *
 * <ul>
 *   <li>키는 좌석 id 오름차순으로 잡는다. 좌석 여러 개를 서로 다른 순서로 잡는 두 요청이 맞물려 기다리는 것을 막는다.</li>
 *   <li>하나라도 {@code lockWait} 안에 못 잡으면 이미 잡은 키를 풀고 409 SEAT_BUSY로 실패시킨다.</li>
 *   <li>풀기는 {@code action}이 끝난 뒤 finally에서 한다. {@code action}이 {@code @Transactional} 메서드면 커밋이
 *       끝난 뒤에 풀리므로, 커밋 전에 다음 요청이 들어와 옛 좌석 상태를 읽는 일이 없다.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.reservation", name = "lock-strategy", havingValue = "redis")
public class SeatLock {

    private static final String KEY_PREFIX = "lock:schedule-seat:";

    private final RedissonClient redisson;
    private final ReservationProperties properties;

    public <T> T executeWithLocks(List<Long> seatIds, Supplier<T> action) {
        List<RLock> acquired = new ArrayList<>();
        try {
            for (Long seatId : seatIds.stream().sorted().toList()) {
                RLock lock = redisson.getLock(KEY_PREFIX + seatId);
                if (!tryLock(lock)) {
                    throw new BusinessException(ErrorCode.SEAT_BUSY);
                }
                acquired.add(lock);
            }
            return action.get();
        } finally {
            release(acquired);
        }
    }

    private boolean tryLock(RLock lock) {
        try {
            return lock.tryLock(properties.lockWait().toMillis(), properties.lockLease().toMillis(),
                    TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.SEAT_BUSY);
        }
    }

    /** 잡은 순서의 반대로 푼다. lease가 먼저 끝나 이미 풀린 락은 건너뛴다. */
    private void release(List<RLock> acquired) {
        for (int i = acquired.size() - 1; i >= 0; i--) {
            RLock lock = acquired.get(i);
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
