package io.github.item9009.ticketing.reservation.service;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 예매의 동시성 제어 방식. 2개월차에 방식별로 같은 조건에서 비교하려고 설정으로 바꿔 끼울 수 있게 했습니다.
 * 방식을 정하면 선택하지 않은 쪽은 정리합니다. (#44)
 *
 * @param lockWait  {@code redis}에서 좌석 락을 기다리는 최대 시간. 넘기면 409 SEAT_BUSY. 비관적 락의 대기(5초)와 맞췄다.
 * @param lockLease {@code redis}에서 락을 쥐고 있을 수 있는 최대 시간. 예매 트랜잭션이 이보다 길어지면 락이 먼저 풀려
 *                  중복이 생길 수 있으므로, 평소 소요 시간(수십 ms)보다 충분히 길게 잡는다.
 */
@ConfigurationProperties("app.reservation")
public record ReservationProperties(
        @DefaultValue("pessimistic") LockStrategy lockStrategy,
        @DefaultValue("5s") Duration lockWait,
        @DefaultValue("10s") Duration lockLease) {

    public enum LockStrategy {
        /** 락 없음. 중복 예매가 생기는 MVP 구현이라 비교 기준선으로만 쓴다. (ADR-002, #37) */
        NONE,
        /** 좌석 행을 {@code SELECT ... FOR UPDATE}로 잠근다. (#40) */
        PESSIMISTIC,
        /** 읽을 때의 version과 같을 때만 UPDATE한다. 충돌하면 재시도 없이 실패시킨다. (#41) */
        OPTIMISTIC,
        /** 트랜잭션 바깥에서 Redis 좌석 락을 잡고, DB에는 락 없이(none과 같은 쿼리) 들어간다. (#43) */
        REDIS
    }
}
