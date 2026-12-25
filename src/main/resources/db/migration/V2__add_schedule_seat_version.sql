-- =====================================================================
-- V2: schedule_seat.version 추가 (#41, 2개월차 낙관적 락)
--  - 좌석을 예매할 때 읽은 version과 같을 때만 UPDATE하는 비교용 컬럼
--  - 기존 행은 0으로 시작한다
-- =====================================================================

ALTER TABLE schedule_seat
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 COMMENT '낙관적 락 버전 (예매할 때마다 1 증가)' AFTER status;
