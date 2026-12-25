package io.github.item9009.ticketing.reservation.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 예매의 동시성 제어 방식. 2개월차에 방식별로 같은 조건에서 비교하려고 설정으로 바꿔 끼울 수 있게 했습니다.
 * 방식을 정하면 선택하지 않은 쪽은 정리합니다. (#44)
 */
@ConfigurationProperties("app.reservation")
public record ReservationProperties(@DefaultValue("pessimistic") LockStrategy lockStrategy) {

    public enum LockStrategy {
        /** 락 없음. 중복 예매가 생기는 MVP 구현이라 비교 기준선으로만 쓴다. (ADR-002, #37) */
        NONE,
        /** 좌석 행을 {@code SELECT ... FOR UPDATE}로 잠근다. (#40) */
        PESSIMISTIC,
        /** 읽을 때의 version과 같을 때만 UPDATE한다. 충돌하면 재시도 없이 실패시킨다. (#41) */
        OPTIMISTIC
    }
}
