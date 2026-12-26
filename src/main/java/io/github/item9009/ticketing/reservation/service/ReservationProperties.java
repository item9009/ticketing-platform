package io.github.item9009.ticketing.reservation.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 예매의 동시성 제어 방식. 2개월차에 비관적 락·낙관적 락·Redis 분산락·락 없음을 같은 조건에서 비교했고(#44),
 * 비관적 락을 선택했다(ADR-015). 낙관적 락·Redis 분산락 코드는 지웠고, 비교 당시 코드는 태그 {@code lock-comparison}에 있다.
 */
@ConfigurationProperties("app.reservation")
public record ReservationProperties(@DefaultValue("pessimistic") LockStrategy lockStrategy) {

    public enum LockStrategy {
        /** 락 없음. 중복 예매가 생기는 MVP 구현이라 비교 기준선으로만 쓴다. (ADR-002, #37) */
        NONE,
        /** 좌석 행을 {@code SELECT ... FOR UPDATE}로 잠근다. 운영 기본값. (#40, ADR-015) */
        PESSIMISTIC
    }
}
