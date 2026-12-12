-- =====================================================================
-- V1: 초기 스키마 (README 8. ERD 기준)
--  - 문자셋 utf8mb4, 상태값은 VARCHAR(20) + @Enumerated(EnumType.STRING)
--  - 모든 테이블에 created_at, updated_at (BaseTimeEntity)
--  - MVP에서는 FK 제약을 건다 (ADR-003)
--  - reservation_seat.schedule_seat_id 단독 UNIQUE는 일부러 걸지 않는다 (2개월차 중복 예매 재현용)
-- =====================================================================

CREATE TABLE member
(
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '회원 ID',
    email      VARCHAR(255) NOT NULL COMMENT '이메일',
    password   VARCHAR(100) NOT NULL COMMENT '비밀번호 (BCrypt)',
    name       VARCHAR(50)  NOT NULL COMMENT '이름',
    role       VARCHAR(20)  NOT NULL COMMENT '권한 (USER, ADMIN)',
    created_at DATETIME(6)  NOT NULL COMMENT '생성일시',
    updated_at DATETIME(6)  NOT NULL COMMENT '수정일시',
    PRIMARY KEY (id),
    CONSTRAINT uk_member_email UNIQUE (email)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT = '회원';

CREATE TABLE performance
(
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '공연 ID',
    title           VARCHAR(200) NOT NULL COMMENT '공연명',
    venue_name      VARCHAR(100) NOT NULL COMMENT '공연장명',
    start_date      DATE         NOT NULL COMMENT '공연 시작일',
    end_date        DATE         NOT NULL COMMENT '공연 종료일',
    running_minutes INT          NOT NULL COMMENT '관람 시간(분)',
    booking_open_at DATETIME(6)  NOT NULL COMMENT '예매 오픈 일시',
    status          VARCHAR(20)  NOT NULL COMMENT '공개 상태 (READY, OPEN, CLOSED)',
    created_at      DATETIME(6)  NOT NULL COMMENT '생성일시',
    updated_at      DATETIME(6)  NOT NULL COMMENT '수정일시',
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT = '공연';

CREATE TABLE seat_grade
(
    id             BIGINT      NOT NULL AUTO_INCREMENT COMMENT '좌석 등급 ID',
    performance_id BIGINT      NOT NULL COMMENT '공연 ID',
    name           VARCHAR(20) NOT NULL COMMENT '등급명 (VIP, R, S)',
    price          INT         NOT NULL COMMENT '가격',
    created_at     DATETIME(6) NOT NULL COMMENT '생성일시',
    updated_at     DATETIME(6) NOT NULL COMMENT '수정일시',
    PRIMARY KEY (id),
    CONSTRAINT uk_seat_grade_performance_name UNIQUE (performance_id, name),
    CONSTRAINT fk_seat_grade_performance FOREIGN KEY (performance_id) REFERENCES performance (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT = '좌석 등급';

CREATE TABLE schedule
(
    id             BIGINT      NOT NULL AUTO_INCREMENT COMMENT '회차 ID',
    performance_id BIGINT      NOT NULL COMMENT '공연 ID',
    start_at       DATETIME(6) NOT NULL COMMENT '회차 시작 일시',
    created_at     DATETIME(6) NOT NULL COMMENT '생성일시',
    updated_at     DATETIME(6) NOT NULL COMMENT '수정일시',
    PRIMARY KEY (id),
    CONSTRAINT uk_schedule_performance_start_at UNIQUE (performance_id, start_at),
    CONSTRAINT fk_schedule_performance FOREIGN KEY (performance_id) REFERENCES performance (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT = '회차';

CREATE TABLE schedule_seat
(
    id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '회차별 좌석 ID',
    schedule_id   BIGINT      NOT NULL COMMENT '회차 ID',
    seat_grade_id BIGINT      NOT NULL COMMENT '좌석 등급 ID',
    section       VARCHAR(20) NOT NULL COMMENT '구역',
    seat_row      VARCHAR(10) NOT NULL COMMENT '열',
    seat_number   INT         NOT NULL COMMENT '좌석 번호',
    status        VARCHAR(20) NOT NULL COMMENT '좌석 상태 (AVAILABLE, RESERVED)',
    created_at    DATETIME(6) NOT NULL COMMENT '생성일시',
    updated_at    DATETIME(6) NOT NULL COMMENT '수정일시',
    PRIMARY KEY (id),
    CONSTRAINT uk_schedule_seat_position UNIQUE (schedule_id, section, seat_row, seat_number),
    INDEX idx_schedule_seat_schedule_status (schedule_id, status),
    INDEX idx_schedule_seat_seat_grade (seat_grade_id),
    CONSTRAINT fk_schedule_seat_schedule FOREIGN KEY (schedule_id) REFERENCES schedule (id),
    CONSTRAINT fk_schedule_seat_seat_grade FOREIGN KEY (seat_grade_id) REFERENCES seat_grade (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT = '회차별 좌석';

CREATE TABLE reservation
(
    id             BIGINT      NOT NULL AUTO_INCREMENT COMMENT '예매 ID',
    reservation_no VARCHAR(64) NOT NULL COMMENT '예매번호 (외부 노출용)',
    member_id      BIGINT      NOT NULL COMMENT '회원 ID',
    schedule_id    BIGINT      NOT NULL COMMENT '회차 ID',
    status         VARCHAR(20) NOT NULL COMMENT '예매 상태 (CONFIRMED, CANCELLED)',
    total_price    INT         NOT NULL COMMENT '총 결제 금액',
    confirmed_at   DATETIME(6) NULL COMMENT '예매 확정 일시 (4개월차 PENDING 도입 대비 NULL 허용)',
    cancelled_at   DATETIME(6) NULL COMMENT '예매 취소 일시',
    created_at     DATETIME(6) NOT NULL COMMENT '생성일시',
    updated_at     DATETIME(6) NOT NULL COMMENT '수정일시',
    PRIMARY KEY (id),
    CONSTRAINT uk_reservation_reservation_no UNIQUE (reservation_no),
    INDEX idx_reservation_member_created_at (member_id, created_at),
    INDEX idx_reservation_schedule_member_status (schedule_id, member_id, status),
    CONSTRAINT fk_reservation_member FOREIGN KEY (member_id) REFERENCES member (id),
    CONSTRAINT fk_reservation_schedule FOREIGN KEY (schedule_id) REFERENCES schedule (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT = '예매';

CREATE TABLE reservation_seat
(
    id               BIGINT      NOT NULL AUTO_INCREMENT COMMENT '예매 좌석 ID',
    reservation_id   BIGINT      NOT NULL COMMENT '예매 ID',
    schedule_seat_id BIGINT      NOT NULL COMMENT '회차별 좌석 ID',
    price            INT         NOT NULL COMMENT '예매 당시 가격',
    created_at       DATETIME(6) NOT NULL COMMENT '생성일시',
    updated_at       DATETIME(6) NOT NULL COMMENT '수정일시',
    PRIMARY KEY (id),
    CONSTRAINT uk_reservation_seat_reservation_seat UNIQUE (reservation_id, schedule_seat_id),
    INDEX idx_reservation_seat_schedule_seat (schedule_seat_id), -- UNIQUE 아님 (위 주석 참고)
    CONSTRAINT fk_reservation_seat_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT fk_reservation_seat_schedule_seat FOREIGN KEY (schedule_seat_id) REFERENCES schedule_seat (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT = '예매 좌석';
