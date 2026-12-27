# 🎫 공연·팝업 티켓 예매 플랫폼

[![CI](https://github.com/item9009/ticketing-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/item9009/ticketing-platform/actions/workflows/ci.yml)

인기 공연·팝업의 좌석을 오픈 시간에 선착순으로 예매하는 플랫폼입니다.

> 이 프로젝트는 **모놀리식 MVP에서 시작해, 문제를 재현하고 측정하고 개선하면서 아키텍처를 단계적으로 진화시키는 과정**을 기록합니다.
> 모든 개선은 `문제 재현 → 측정 → 개선 → 재측정` 순서를 따르고, 중요한 결정은 하단의 ADR에 남깁니다.

---

## 1. 기술 스택 (v1 기준)

| 구분 | 기술 |
|---|---|
| Language / Framework | Java 21, Spring Boot 4.2 |
| Persistence | Spring Data JPA, MySQL 8.4, Flyway |
| Security | Spring Security, JWT (Access Token) |
| Test | JUnit 5, Testcontainers (MySQL) |
| API 문서 | springdoc-openapi (Swagger UI) |
| CI/CD · 배포 | GitHub Actions, Docker, Docker Compose, AWS EC2 (→ ADR-012) |
| 이후 도입 예정 | Redis, k6, Prometheus/Grafana, Resilience4j, Kafka, Spring Batch |

---

## 2. 아키텍처 진화 로드맵

| 단계 | 기간 | 주제 | 핵심 |
|---|---|---|---|
| v1 | 1개월차 | 모놀리식 MVP | 도메인 설계, REST API, 테스트, CI/CD, 배포 |
| v1.1 | 2개월차 | 동시성 제어 | 중복 예매 재현·원인 분석 → 비관적 락 / 낙관적 락 / Redis 분산락 비교, k6 부하 테스트, 모니터링 |
| v1.2 | 3개월차 | 트래픽 대응 | Redis 대기열, 캐싱, 인덱스·쿼리 튜닝 |
| v2 | 4개월차 | 결제 | PG 테스트 연동, 멱등성 키, 상태 머신, 보상 처리, Resilience4j, 사용자용 최소 화면(로그인·공연 조회·좌석 선택·대기열·결제·내 예매) |
| v3 | 5개월차 | 이벤트 기반 분리 | Kafka, 트랜잭셔널 아웃박스, 비동기 알림·정산, Spring Batch |
| — | 6개월차 | 마무리 | 장애 시나리오 테스트, 아키텍처 변천사, 문서화 |

### v1 구조 (1개월차 모놀리식 MVP)

이후 단계에서 구조를 바꿀 때 비교할 기준입니다. 노드별 근거 소스는 각 다이어그램의 인터랙티브 HTML에서 확인할 수 있습니다 (내려받아 브라우저로 열기). 버전별 그림과 바뀐 이유는 [docs/architecture/README.md](docs/architecture/README.md)에 모읍니다.

![1개월차 아키텍처](docs/architecture/v1-monolith/architecture.svg)

예매 생성(R1)의 검증 순서와 락 없는 구간(ADR-002). 2개월차 동시성 작업의 "변경 전" 기록입니다.

![예매 생성 R1 시퀀스](docs/architecture/v1-monolith/reservation-r1-sequence.svg)

배포 구성(#11, ADR-012). EC2 한 대에 app과 MySQL 컨테이너를 함께 띄우고, 배포는 서버에서 직접 pull·빌드합니다. 2개월차 측정은 이 구성에서 시작합니다.

![v1 배포 구조](docs/architecture/v1-monolith/deployment.svg)

| 다이어그램 | 이미지 | 인터랙티브 |
|---|---|---|
| 아키텍처 | [architecture.svg](docs/architecture/v1-monolith/architecture.svg) | [architecture.html](docs/architecture/v1-monolith/architecture.html) |
| 예매 생성 (R1) 시퀀스 | [reservation-r1-sequence.svg](docs/architecture/v1-monolith/reservation-r1-sequence.svg) | [reservation-r1-sequence.html](docs/architecture/v1-monolith/reservation-r1-sequence.html) |
| 배포 | [deployment.svg](docs/architecture/v1-monolith/deployment.svg) | [deployment.html](docs/architecture/v1-monolith/deployment.html) |
| ERD (V1 스키마) | [erd.svg](docs/architecture/v1-monolith/erd.svg) | [erd.html](docs/architecture/v1-monolith/erd.html) |

---

## 3. 사용자 역할

| 역할 | 권한 |
|---|---|
| 비회원 | 공개된 공연·회차·좌석 조회 |
| 회원 | 조회, 예매, 내 예매 내역 확인, 예매 취소 |
| 관리자 | 공연·회차·좌석 등록, 공연 공개 상태 변경 (MVP에서는 화면 없이 API로만) |

---

## 4. 핵심 도메인

| 도메인 | 설명 | 주요 속성 |
|---|---|---|
| 회원 (Member) | 예매하는 사람 | 이메일, 비밀번호, 이름, 권한 |
| 공연 (Performance) | 공연이나 팝업 하나 | 제목, 장소, 기간, 관람 시간, 예매 오픈 일시, 공개 상태 |
| 회차 (Schedule) | 공연의 특정 날짜·시간 | 공연(N:1), 시작 일시 |
| 좌석 등급 (SeatGrade) | 등급별 가격 | VIP·R·S, 가격 |
| 회차별 좌석 (ScheduleSeat) | 특정 회차의 특정 좌석 | 회차, 구역·열·번호, 등급, 상태 |
| 예매 (Reservation) | 회원이 좌석을 예매한 기록 | 예매번호, 회원, 회차, 좌석들, 총액, 상태 |

좌석은 **회차 단위**로 관리합니다. 같은 A열 1번이라도 회차마다 상태가 다르기 때문입니다. (→ ADR-001)

---

## 5. MVP 기능 (1개월차)

- [x] 회원가입, 로그인 (JWT Access Token)
- [x] 공연 목록·상세, 회차 목록 조회 (공개 상태인 공연만)
- [x] 회차별 좌석 배치도와 잔여석 조회
- [x] 좌석 선택 후 예매
- [x] 내 예매 목록 조회, 예매 취소
- [x] 관리자: 공연·회차·좌석 등록, 공연 공개 상태 변경

**MVP에서 하지 않는 것:** 결제(4개월차), 대기열(3개월차), 알림(5개월차), 리프레시 토큰(시점 미정, ADR-005), 관리자 화면, 소셜 로그인, 할인·쿠폰

---

## 6. 정책

| 번호 | 정책 | 내용 |
|---|---|---|
| P1 | 좌석 방식 | 지정석. 사용자가 좌석을 직접 선택 |
| P2 | 1회 예매 최대 좌석 수 | 4석 |
| P3 | 1인당 회차별 한도 | 같은 회차에서 `CONFIRMED` 상태 예매 기준 누적 4석까지 (취소된 예매는 제외) |
| P4 | 오픈 전 예매 불가 | `booking_open_at` 이전 요청은 거절 |
| P5 | 예매 상태 | MVP는 요청 즉시 `CONFIRMED`. 4개월차에 `PENDING`(좌석 임시 점유 5분) → `CONFIRMED`로 확장 |
| P6 | 취소 가능 기한 | 회차 시작 24시간 전까지. 취소 수수료는 MVP에서 제외 |
| P7 | 중복 예매 불가 | 같은 회차의 같은 좌석은 한 명만. **MVP에서는 락 없이 구현**하고 2개월차에 재현·해결 (→ ADR-002) |
| P8 | 예매 마감 | 회차 시작 1시간 전까지 예매 가능. 이후 요청은 거절 |
| P9 | 공개 상태 | `READY` 공연은 노출하지 않음. `OPEN`·`CLOSED`는 조회할 수 있고, 예매는 `OPEN`만 가능 (→ ADR-010) |

---

## 7. 비기능 요구사항 (목표 수치)

부하 테스트의 기준으로 삼기 위해 미리 가정한 값입니다.

- **가정 시나리오:** 좌석 1,000석인 회차에 오픈 시점 동시 사용자 10,000명
- **정합성:** 중복 예매 0건 (최우선)
- **응답시간:** 좌석 조회 p95 ≤ 200ms, 예매 요청 p95 ≤ 500ms
- **시간 기준:** 서버(JVM)·DB·JDBC 커넥션 모두 `Asia/Seoul`로 통일 (→ ADR-006)

---

## 8. ERD

> 컬럼 타입과 복합 UNIQUE까지 담은 ERD 이미지: [docs/architecture/v1-monolith/erd.svg](docs/architecture/v1-monolith/erd.svg)

```mermaid
erDiagram
    MEMBER ||--o{ RESERVATION : "예매한다"
    PERFORMANCE ||--o{ SEAT_GRADE : "등급을 가진다"
    PERFORMANCE ||--o{ SCHEDULE : "회차를 가진다"
    SCHEDULE ||--o{ SCHEDULE_SEAT : "좌석을 가진다"
    SEAT_GRADE ||--o{ SCHEDULE_SEAT : "등급이 매겨진다"
    SCHEDULE ||--o{ RESERVATION : "예매된다"
    RESERVATION ||--|{ RESERVATION_SEAT : "좌석을 포함한다"
    SCHEDULE_SEAT ||--o{ RESERVATION_SEAT : "예매 이력"

    MEMBER {
        bigint id PK "회원 ID"
        varchar(255) email UK "이메일"
        varchar(100) password "비밀번호 (BCrypt)"
        varchar(50) name "이름"
        varchar(20) role "권한 (USER, ADMIN)"
        datetime created_at "생성일시"
        datetime updated_at "수정일시"
    }
    PERFORMANCE {
        bigint id PK "공연 ID"
        varchar(200) title "공연명"
        varchar(100) venue_name "공연장명"
        date start_date "공연 시작일"
        date end_date "공연 종료일"
        int running_minutes "관람 시간(분)"
        datetime booking_open_at "예매 오픈 일시"
        varchar(20) status "공개 상태 (READY, OPEN, CLOSED)"
        datetime created_at "생성일시"
        datetime updated_at "수정일시"
    }
    SEAT_GRADE {
        bigint id PK "좌석 등급 ID"
        bigint performance_id FK "공연 ID"
        varchar(20) name "등급명 (VIP, R, S)"
        int price "가격"
        datetime created_at "생성일시"
        datetime updated_at "수정일시"
    }
    SCHEDULE {
        bigint id PK "회차 ID"
        bigint performance_id FK "공연 ID"
        datetime start_at "회차 시작 일시"
        datetime created_at "생성일시"
        datetime updated_at "수정일시"
    }
    SCHEDULE_SEAT {
        bigint id PK "회차별 좌석 ID"
        bigint schedule_id FK "회차 ID"
        bigint seat_grade_id FK "좌석 등급 ID"
        varchar(20) section "구역"
        varchar(10) seat_row "열"
        int seat_number "좌석 번호"
        varchar(20) status "좌석 상태 (AVAILABLE, RESERVED)"
        datetime created_at "생성일시"
        datetime updated_at "수정일시"
    }
    RESERVATION {
        bigint id PK "예매 ID"
        varchar(64) reservation_no UK "예매번호 (외부 노출용)"
        bigint member_id FK "회원 ID"
        bigint schedule_id FK "회차 ID"
        varchar(20) status "예매 상태 (CONFIRMED, CANCELLED)"
        int total_price "총 결제 금액"
        datetime confirmed_at "예매 확정 일시"
        datetime cancelled_at "예매 취소 일시"
        datetime created_at "생성일시"
        datetime updated_at "수정일시"
    }
    RESERVATION_SEAT {
        bigint id PK "예매 좌석 ID"
        bigint reservation_id FK "예매 ID"
        bigint schedule_seat_id FK "회차별 좌석 ID"
        int price "예매 당시 가격"
        datetime created_at "생성일시"
        datetime updated_at "수정일시"
    }
```

### 설계 포인트

1. **좌석의 현재 상태와 예매 이력 분리**
   - `schedule_seat.status`: 지금 이 좌석이 비어 있는지 (현재 상태)
   - `reservation_seat`: 누가 언제 예매했는지 (이력). 취소해도 기록은 남고 좌석만 `AVAILABLE`로 돌아갑니다.
2. **예매 당시 가격 스냅샷:** `reservation_seat.price`. 등급 가격이 바뀌어도 기존 예매 금액은 유지됩니다. 4개월차 결제·환불에서 필요합니다.
3. **내부 ID와 외부 예매번호 분리:** API에는 auto increment `id` 대신 `reservation_no`를 노출합니다. 판매량 추정이나 다른 사람의 예매를 순서대로 조회하는 시도를 막고, 4개월차에 PG 주문번호(orderId)로 그대로 사용합니다. (→ ADR-007)
4. **상태값은 VARCHAR + `@Enumerated(EnumType.STRING)`:** MySQL ENUM 대신 사용해서 `PENDING`, `EXPIRED` 같은 상태를 DDL 변경 없이 추가합니다.
5. **`confirmed_at`:** MVP에서는 `created_at`과 같은 값이지만, 4개월차에 `PENDING`이 생기면 "결제가 끝나 확정된 시각"을 뜻하게 됩니다.
6. **공통 `BaseTimeEntity`:** 모든 테이블에 `created_at`, `updated_at`을 둡니다. 2개월차에 좌석 상태가 언제 바뀌었는지 추적하는 데 사용합니다.
7. **VARCHAR 길이는 명시합니다:** 상태값은 `VARCHAR(20)`으로 두고 JPA에서도 `@Column(length = 20)`을 함께 지정합니다(기본값 255). 비밀번호는 BCrypt 60자에 `{bcrypt}` 접두사와 알고리즘 변경 여유를 고려해 100자, 예매번호는 PG 주문번호 최대 길이(64자)에 맞춥니다. 문자셋은 `utf8mb4`입니다.
8. **`row` 대신 `seat_row`:** `ROW`는 MySQL 8 예약어입니다.
9. **서비스에서 검증할 정합성:** `schedule_seat.seat_grade_id`는 같은 공연의 등급이어야 하지만 DB 제약으로는 막을 수 없습니다. 좌석 생성 서비스에서 검증하고 테스트로 보장합니다.

### 제약 조건과 인덱스

| 테이블 | 종류 | 컬럼 | 이유 |
|---|---|---|---|
| member | UNIQUE | email | 이메일 중복 가입 방지 |
| seat_grade | UNIQUE | (performance_id, name) | 한 공연에 같은 등급 중복 방지 |
| schedule | UNIQUE | (performance_id, start_at) | 같은 시간 회차 중복 방지 |
| schedule_seat | UNIQUE | (schedule_id, section, seat_row, seat_number) | 한 회차에 같은 좌석 중복 생성 방지 |
| schedule_seat | INDEX | (schedule_id, status) | 좌석 배치도·잔여석 조회 |
| reservation | UNIQUE | reservation_no | 예매번호 중복 방지, 예매번호로 조회 |
| reservation | INDEX | (member_id, created_at) | 내 예매 목록 (최신순) |
| reservation | INDEX | (schedule_id, member_id, status) | P3: 회차별 1인당 `CONFIRMED` 좌석 수 확인 |
| reservation_seat | UNIQUE | (reservation_id, schedule_seat_id) | 예매 하나에 같은 좌석이 두 번 들어가는 것 방지 |
| 전체 | FK | 연관관계 컬럼 | MVP에서는 DB FK 제약 사용 (→ ADR-003) |

> ⚠️ **일부러 넣지 않은 제약:** `reservation_seat.schedule_seat_id` 단독 UNIQUE는 걸지 않습니다. 걸면 2개월차에 다른 사용자 간 중복 예매를 재현할 수 없고, 취소 후 재예매도 막힙니다. "DB 제약으로 막는 방법"은 2개월차 비교 후보였으나 로드맵 시트에 없어 보류했습니다(#42).
> `(reservation_id, schedule_seat_id)` UNIQUE는 예매 하나 안에서만 적용되므로 이 재현에 영향을 주지 않습니다.

> 잔여석 수는 별도 컬럼 없이 `schedule_seat`의 COUNT로 계산합니다. (→ ADR-004)

### 나중에 추가할 컬럼과 테이블 (의도적으로 미룸)

| 시점 | 추가 대상 | 용도 |
|---|---|---|
| 2개월차 | ~~`schedule_seat.version`~~ | 낙관적 락 (#41에서 V2로 추가, 비교 후 선택하지 않아 #44에서 V3로 제거) |
| 시점 미정 | 리프레시 토큰 (Redis) | 로그인 유지 (→ ADR-005) |
| 4개월차 | `PENDING`·`EXPIRED` 상태, 좌석 점유 만료 일시 | 결제 대기 중 좌석 임시 점유 |
| 4개월차 | 결제 테이블 | 결제 상태 머신, 멱등성 키 |
| 5개월차 | 아웃박스 테이블 | 트랜잭셔널 아웃박스 |

필요해지는 시점에 마이그레이션으로 추가하고, 그 이유를 ADR에 남깁니다.

---

## 9. API 명세

- 설계 문서: [docs/api-spec.md](docs/api-spec.md) (공통 규칙, 엔드포인트, 에러 코드)
- Swagger UI: 앱 실행 후 `/swagger-ui.html` (로컬: http://localhost:8080/swagger-ui.html, OpenAPI JSON: `/v3/api-docs`)
  - 코드에서 생성되므로 엔드포인트·요청/응답 스키마는 항상 실제 코드와 같습니다. 정책·에러 코드의 기준은 위 설계 문서입니다.
  - 로그인(A2)으로 받은 `accessToken`을 **Authorize**에 넣으면 자물쇠 표시된 API(USER·ADMIN)를 호출할 수 있습니다.
  - 운영 서버는 HTTP라서 토큰과 비밀번호가 평문으로 전송됩니다. 데모 계정만 사용합니다 (#29).

## 10. 실행 방법

**필요한 것:** JDK 21, Docker Desktop

```bash
# 1. 로컬 MySQL 실행 (Asia/Seoul, utf8mb4)
docker compose up -d

# 2. 애플리케이션 실행 (Flyway가 스키마를 자동 생성)
./gradlew bootRun          # Windows: .\gradlew.bat bootRun

# 3. 확인
curl http://localhost:8080/actuator/health   # {"status":"UP"}
```

**환경 변수 (로컬에서 `gradlew`로 실행하면 없어도 됩니다)**

| 이름 | 용도 |
|---|---|
| `JWT_SECRET` | 토큰 서명 키 (32바이트 이상). 없으면 시작에 실패합니다. `gradlew bootRun`·`test`는 개발용 키를 넣어 주고, IDE나 jar로 실행할 때는 직접 지정합니다 |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | 지정하면 시작 시 ADMIN 계정 생성 (ADR-009) |

**테스트:** `./gradlew test` (Testcontainers가 MySQL 컨테이너를 띄우므로 Docker가 켜져 있어야 합니다)

**부하 테스트:** k6 시나리오(같은 좌석에 몰림, 여러 좌석에 분산)와 실행 방법은 [docs/load-test.md](docs/load-test.md)에 있습니다 (#46).

**DB 접속 정보 (로컬):** `localhost:3306` / DB `ticketing` / 계정 `ticketing` · `ticketing`
3306 포트를 이미 쓰고 있으면 `MYSQL_PORT=3307 docker compose up -d`로 바꾸고, 실행 시 `DB_URL`을 같은 포트로 지정합니다.

### 모니터링 대시보드 열기 (로컬 전용, #47)

Prometheus·Grafana가 앱 지표(요청 수·p95·에러율, DB 커넥션 풀, JVM)를 보여 줍니다. 운영 서버에는 올리지 않습니다 (ADR-014).

```bash
# 1. 모니터링 컨테이너까지 함께 실행 (모니터링은 profile이라 따로 켭니다)
docker compose --profile monitoring up -d

# 2. 앱 실행 (로컬 프로필은 /actuator/prometheus 를 엽니다)
./gradlew bootRun          # Windows: .\gradlew.bat bootRun
```

| 무엇 | 주소 | 확인 |
|---|---|---|
| Grafana 대시보드 | http://localhost:3000 | 왼쪽 메뉴 **Dashboards → 티켓팅 플랫폼 개요**. 로그인 없이 볼 수 있습니다 |
| Prometheus | http://localhost:9090/targets | `ticketing-app`이 **UP**이면 수집 중입니다 |
| 앱 지표 원본 | http://localhost:8080/actuator/prometheus | 지표 텍스트가 보이면 정상입니다 |

- 패널에 데이터가 없으면 앱이 떠 있는지, 위 `targets`가 UP인지 먼저 확인합니다. 요청이 없는 구간은 p95 같은 패널이 비어 있는 것이 정상입니다.
- 부하를 걸어 보려면 [docs/load-test.md](docs/load-test.md)의 k6를 실행하고, 대시보드 시간 범위를 "Last 5 minutes"로 줄입니다.
- 모니터링만 끄기: `docker compose --profile monitoring stop prometheus grafana`. 상세: [docs/monitoring.md](docs/monitoring.md)

### Docker 이미지로 실행 (배포용)

`Dockerfile`이 jar를 빌드해 JRE 이미지에 담습니다. 이미지는 `prod` 프로필로 실행되고, 시간대는 Asia/Seoul로 고정됩니다 (ADR-006).

```bash
docker build -t ticketing-platform .
docker run -d -p 8080:8080 \
  -e DB_URL='jdbc:mysql://<DB 호스트>:3306/ticketing?connectionTimeZone=Asia/Seoul&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8' \
  -e DB_USERNAME=... -e DB_PASSWORD=... -e JWT_SECRET=... \
  ticketing-platform
```

`prod` 프로필은 DB 접속 정보와 `JWT_SECRET`에 기본값이 없어, 하나라도 빠지면 시작에 실패합니다. SQL 로그는 남기지 않습니다.

### 클라우드 배포 (AWS EC2 한 대 + Docker Compose)

`compose.prod.yaml`이 이 이미지와 MySQL 8.4를 함께 띄웁니다. 값은 `.env`로 넘깁니다 (`.env.example` 참고).

```bash
cp .env.example .env   # 값 변경
docker compose -f compose.prod.yaml up -d --build
```

EC2 생성부터 재배포·백업까지의 절차는 [docs/deploy.md](docs/deploy.md), 구성을 고른 이유는 ADR-012에 있습니다. 구성도: [deployment.svg](docs/architecture/v1-monolith/deployment.svg)

**배포:** AWS 시드니 리전 EC2에서 운영합니다. 크레딧을 아끼려고 쓰지 않는 기간에는 서버를 중지하고 다시 시작하면 IP가 바뀌어, 주소는 문서에 고정해 두지 않습니다.

## 11. 성능 측정 기록

> 2개월차부터 단계별 측정 결과를 기록합니다.

| 단계 | 시나리오 | TPS | p95 | 중복 예매 | 비고 |
|---|---|---|---|---|---|
| v1 (락 없음) | 같은 좌석 1개에 동시 2명 | 미측정 | 미측정 | 0/20 라운드 | 한 명은 항상 `CannotAcquireLockException`으로 실패 |
| v1 (락 없음) | 같은 좌석 1개에 동시 10명 | 미측정 | 미측정 | 10~15/20 라운드 (초과 예매 10~15건) | 라운드당 최대 2건이 CONFIRMED |
| v1 (락 없음) | 같은 좌석 1개에 동시 50명 | 미측정 | 미측정 | 19/20 라운드 (초과 예매 19~20건) | 라운드당 최대 2~3건이 CONFIRMED |
| v1.1 비관적 락 (#40) | 같은 좌석 1개에 동시 2명 | 미측정 | 미측정 | 0/20 라운드 | 실패는 모두 `SEAT_ALREADY_RESERVED`, 교착 0. 라운드 소요 평균 32ms |
| v1.1 비관적 락 (#40) | 같은 좌석 1개에 동시 10명 | 미측정 | 미측정 | 0/20 라운드 | 실패는 모두 `SEAT_ALREADY_RESERVED`, 교착 0. 라운드 소요 평균 56ms |
| v1.1 비관적 락 (#40) | 같은 좌석 1개에 동시 50명 | 미측정 | 미측정 | 0/20 라운드 | 실패는 모두 `SEAT_ALREADY_RESERVED`, 교착 0. 라운드 소요 평균 159ms |
| v1.1 낙관적 락 (#41) | 같은 좌석 1개에 동시 2명 | 미측정 | 미측정 | 0/20 라운드 | 실패는 전부 교착(1213) 20건. 라운드 소요 평균 48ms |
| v1.1 낙관적 락 (#41) | 같은 좌석 1개에 동시 10명 | 미측정 | 미측정 | 0/20 라운드 | 교착(1213) 166건, `SEAT_ALREADY_RESERVED` 14건. 라운드 소요 평균 49ms |
| v1.1 낙관적 락 (#41) | 같은 좌석 1개에 동시 50명 | 미측정 | 미측정 | 0/20 라운드 | 교착(1213) 923건, `SEAT_ALREADY_RESERVED` 57건. 라운드 소요 평균 172ms |
| v1.1 Redis 분산락 (#43) | 같은 좌석 1개에 동시 2명 | 미측정 | 미측정 | 0/20 라운드 | 실패는 모두 `SEAT_ALREADY_RESERVED`, 교착 0. 라운드 소요 평균 90ms (첫 라운드에 Redisson 연결 비용 포함, 최대 462ms) |
| v1.1 Redis 분산락 (#43) | 같은 좌석 1개에 동시 10명 | 미측정 | 미측정 | 0/20 라운드 | 실패는 모두 `SEAT_ALREADY_RESERVED`, 교착 0. 라운드 소요 평균 216ms |
| v1.1 Redis 분산락 (#43) | 같은 좌석 1개에 동시 50명 | 미측정 | 미측정 | 0/20 라운드 | 실패는 모두 `SEAT_ALREADY_RESERVED`, 교착 0, `SEAT_BUSY` 0. 라운드 소요 평균 649ms (최대 971ms) |

> 위 표는 JUnit 동시성 테스트(정합성, 2·10·50명)라 TPS·p95는 "미측정"으로 둔다. TPS·p95는 k6로 재며, 방식 비교는 아래 "락 방식 비교 (#44)" 표에 있다 (시나리오·수집 방법: [docs/load-test.md](docs/load-test.md), #46).

### v1 중복 예매 재현 (#37)

`ReservationConcurrencyTest`가 같은 좌석 1개에 N명이 한꺼번에 예매를 요청하는 라운드를 20번 돌리고, 라운드마다 DB에 남은 CONFIRMED 예매 수를 셉니다. 정상이라면 항상 1건입니다.

- **조건:** Testcontainers MySQL 8.4(기본 격리 수준 REPEATABLE READ), 커넥션 풀 60, 로컬 PC, 같은 조건으로 2회 실행. 요청은 `ReservationService.reserve`를 직접 호출하고, 모든 스레드가 `CountDownLatch`로 같은 순간에 출발한다.
- **결과:** 10명 이상이면 중복 예매(P7 위반)가 재현된다. 좌석 하나에 CONFIRMED 예매가 2~3건 남는다. 좌석 상태는 모든 라운드에서 `RESERVED`라서, **좌석만 보면 정상처럼 보이는데 예매 데이터만 어긋난다.**
- **관찰:** 요청 대부분은 중복이 아니라 `CannotAcquireLockException`(MySQL 에러 1213, 교착)으로 실패한다(10명 라운드에서는 요청의 약 85%, 50명 라운드에서는 약 95%). 원인은 아래 트러블슈팅 "동시 예매에서 중복 예매와 교착이 함께 발생함"에서 확인했다. 해결 방식을 비교할 때 이 실패 건수도 함께 본다.
- **재사용:** 시나리오는 `ReservationRaceScenario`와 `ReservationConcurrencyTestBase`로 분리했다. 방식마다 `app.reservation.lock-strategy`만 다른 테스트 클래스를 둔다 (`ReservationConcurrencyTest`: 락 없음, `ReservationPessimisticLockConcurrencyTest`: 비관적 락). 해결된 방식은 "성공 1건, CONFIRMED 1건, 중복 0 라운드"를 검증한다.
- **TPS·p95:** 이 테스트는 정합성 확인용이라 측정하지 않았다. 해결 방식별 처리량은 부하 도구로 따로 잰다.

### Redis 분산락 (#43)

> 이 방식은 #44에서 선택하지 않아 코드와 Redis 구성을 지웠다 (ADR-015). 비교 당시 코드는 태그 `lock-comparison`에 있다. 아래는 구현 당시의 JUnit 측정 기록이다.

`ReservationRedisLockConcurrencyTest`(삭제됨)로 같은 조건(Testcontainers MySQL 8.4, 풀 60, 2·10·50명 × 20라운드)에서 잰다. Redis는 Testcontainers `redis:7.4`, 로컬 PC 한 대에서 앱·MySQL·Redis가 함께 돈다.

- **정합성:** 모든 라운드에서 성공 1건, CONFIRMED 1건, 중복 0, 교착 0. 실패는 전부 `SEAT_ALREADY_RESERVED`(정상 응답)이고 `SEAT_BUSY`(락 대기 초과)는 없었다.
- **지연 (라운드 소요 평균):** 2명 90ms · 10명 216ms · 50명 649ms. 같은 조건의 비관적 락(32 · 56 · 159ms)보다 느리다. 요청 하나가 락 획득(Redis) → 트랜잭션(MySQL) → 락 해제(Redis)를 직렬로 거치고, 락 대기자는 앞 요청이 풀 때 Redis가 보내는 알림을 받아 깨어나기 때문이다. 이 원인은 코드에서 추정한 것이고 계측으로 나눠 보지는 않았다. 50명 라운드는 20회가 다 끝나는 데 약 13초 걸렸다.
- **얻는 것:** 중복 방지가 DB 락과 분리된다. DB 커넥션을 쥔 채 기다리는 요청이 없고(락 대기는 커넥션을 잡기 전에 일어난다), 좌석 한 곳에 몰려도 DB에는 한 요청씩만 들어간다. 이 효과는 요청이 커넥션 풀보다 많아질 때 커지므로 #46 k6 부하 측정에서 따로 본다.
- **대가:** Redis라는 장애 지점이 하나 늘고, 요청마다 왕복이 두 번 더 생긴다. 락 유지 시간(10초)이 트랜잭션보다 먼저 끝나면(GC 정지, DB 지연) 보호가 풀려 중복이 생길 수 있다. 이 경우를 막는 장치(DB 제약, #42 보류)는 아직 없다.

### 락 방식 비교 (#44)

같은 조건에서 방식만 바꿔 k6로 쟀다. `k6/compare.ps1`이 방식마다 서버를 새로 띄우고(`java -jar`), 워밍업(결과 버림) 뒤 시나리오마다 3회씩 돌려 중앙값을 낸다. 실행 사이에 k6가 만든 데이터를 지워 테이블 크기를 같게 유지한다.

- **조건:** 로컬 PC 한 대(앱·MySQL 8.4·Redis 7.4·k6·Prometheus 공용), 동시 50명, Hikari 풀 10(기본), SQL 로그 끔, 방식당 시나리오별 3회. hot-seat는 좌석 20개를 1초 간격으로 50명이 동시에 요청(TPS는 간격이 정하므로 비교하지 않음), spread는 좌석 4,000개에 분산.
- **흔들림:** 한 PC에서 재서 같은 방식도 실행마다 차이가 크다. 아래 표는 중앙값이고, 괄호는 3회의 최소~최대다.

**hot-seat (같은 좌석에 몰림, 좌석 20개 × 50명 × 3회)**

| 방식 | 중복 예매 (3회 합) | 실행당 성공 | 실패 응답 구성 (실행당 중앙값, 요청 1,000건) | p95 (ms) |
|---|---|---|---|---|
| 락 없음 (none) | **37건** (9~16건/회) | 32 (29~36) | `SEAT_ALREADY_RESERVED` 790, `SEAT_BUSY`(교착) 179 | 113 (98~127) |
| 비관적 락 | 0 | 20 | `SEAT_ALREADY_RESERVED` 980 | 197 (194~306) |
| 낙관적 락 | 0 | 20 | `SEAT_ALREADY_RESERVED` 810, `SEAT_BUSY`(교착) 170 | 133 (120~156) |
| Redis 분산락 | 0 | 20 | `SEAT_ALREADY_RESERVED` 980 | **522** (473~575) |

**spread (좌석 4,000개에 분산, 경합 없음, 4,000건 × 3회)**

| 방식 | 중복 | 성공 | TPS (req/s) | p95 (ms) | 풀 pending 최대 |
|---|---|---|---|---|---|
| 락 없음 (none) | 0 | 4,000 | 234 (182~254) | 353 (340~468) | 40 |
| 비관적 락 | 0 | 4,000 | 231 (191~249) | 322 (279~410) | 40 |
| 낙관적 락 | 0 | 4,000 | 252 (233~272) | 297 (251~353) | 40 |
| Redis 분산락 | 0 | 4,000 | 216 (**90**~251) | 347 (303~**1,485**) | 40 |

- **정합성:** 락 없음만 중복이 생겼다. 세 방식은 모든 실행에서 성공 20건·중복 0이었다. 예상 밖 실패(5xx 등)는 모든 실행에서 0%였다.
- **응답의 질:** 낙관적 락은 교착(FK의 S 락 → X 락 업그레이드, #45)이 남아서, 실패한 요청의 약 17%(170/980)가 "이미 예약됨"이 아니라 `SEAT_BUSY`("잠시 후 다시 시도")로 돌아온다. 비관적 락과 Redis는 실패가 전부 `SEAT_ALREADY_RESERVED`다.
- **경합 때의 지연(hot-seat p95):** 낙관적 락(133) < 비관적 락(197) < Redis(522). 낙관적 락이 빠른 것은 실패를 기다리지 않고 바로 돌려주기 때문이고, Redis는 락 획득·해제 왕복이 직렬로 더해져 비관적 락보다 약 2.6배 느렸다 (JUnit 라운드 소요 649ms 대 159ms와 같은 방향).
- **평소 처리량(spread):** 방식 사이의 차이(216~252 req/s)가 같은 방식의 실행 간 차이(최대 약 60 req/s)보다 작아서, **차이가 있다고 말할 수 없다.** 네 방식 모두 풀 pending이 40까지 올라 커넥션 풀(10)이 병목이었고, 락 방식의 비용은 그 뒤에 가려졌다 (#47). Redis 3회차(90 req/s, p95 1,485ms)는 원인을 확인하지 못한 이상치다. 측정 중 PC에서 다른 작업을 했을 가능성이 있어 노이즈로 보고, 중앙값만 썼다.
- **풀 압박(hot-seat):** 풀 active 최대는 비관적 락 6, 낙관적·Redis 4, pending은 모두 0이었다. 동시 50명이 한 좌석에 몰리는 정도로는 비관적 락도 풀을 포화시키지 않았다. "Redis는 커넥션을 쥐지 않고 기다린다"는 이점은 이 부하에서 드러나지 않았다.
- **재현:** 이 비교는 네 방식이 모두 들어 있는 태그 `lock-comparison`에서 `k6/compare.ps1 -Strategies none,pessimistic,optimistic,redis`로 다시 돌릴 수 있다 ([docs/load-test.md](docs/load-test.md)). 이후 낙관적 락·Redis 코드는 지웠다.
- **측정하지 않은 것:** 동시 50명보다 큰 부하, 앱 인스턴스가 여러 대인 경우, 풀 크기에 따른 차이. 위 결론은 이 범위에서만 유효하다.

## 12. 트러블슈팅

> 겪을 때마다 바로 기록합니다.

### 운영용 Compose를 로컬에서 띄우자 컨테이너 이름이 충돌함 (#11)
- **증상:** 배포 전 검증으로 맥북에서 `compose.prod.yaml`을 실행하자 MySQL 컨테이너가 만들어지지 않았다. `Conflict. The container name "/ticketing-mysql" is already in use`
- **원인:** 로컬 개발용 `compose.yaml`과 운영용 `compose.prod.yaml`이 모두 `container_name: ticketing-mysql`을 썼다. Compose 프로젝트 이름(`-p`)을 다르게 줘도, `container_name`을 직접 지정하면 Docker 호스트 전체에서 하나만 쓸 수 있다.
- **해결:** 운영용 컨테이너 이름을 `ticketing-prod-mysql`, `ticketing-prod-app`으로 나누고 `docs/deploy.md`의 명령도 맞췄다.
- **배운 점:** `container_name`을 고정하면 같은 호스트에서 환경을 둘 이상 띄울 수 없다. 환경마다 이름을 다르게 하거나, 고정하지 않고 프로젝트 이름에 맡긴다.

### 동시 예매에서 중복 예매와 교착이 함께 발생함 (#37, #45)
- **증상:** 같은 좌석에 동시 요청을 보내면 (1) 좌석 하나에 CONFIRMED 예매가 2건 이상 생기고, (2) 요청 대부분이 `CannotAcquireLockException`으로 실패한다. 실패는 전부 MySQL 에러 1213(교착)이었고, 락 대기 시간 초과(1205)는 한 건도 없었다. 2명일 때는 중복 없이 한 명이 항상 교착으로 실패한다.
- **원인:** 서로 다른 두 문제가 같은 쿼리 순서에서 나온다. 서비스가 보내는 SQL 순서는 `select schedule_seat`(AVAILABLE 확인) → `insert reservation` → `insert reservation_seat` → `update schedule_seat`이다. 좌석 상태 변경은 메모리에서만 하고, 트랜잭션이 끝날 때 flush되어 맨 마지막에 나간다.
  1. **교착 (S → X 락 업그레이드):** `reservation_seat` INSERT는 FK 검사 때문에 `schedule_seat` 행에 공유 락(S)을 잡는다. S끼리는 호환되어 여러 트랜잭션이 동시에 S를 쥐고, 이어서 UPDATE가 같은 행의 배타 락(X)을 요구하면 서로의 S가 풀리길 기다리는 순환이 생긴다. InnoDB가 교착을 감지해 한쪽을 롤백한다(1213). 롤백된 쪽이 실패로 보이고, 남은 한쪽만 커밋해서 대부분의 라운드에서 성공은 1건이다.
  2. **갱신 손실 (중복 예매):** 좌석 상태는 REPEATABLE READ 스냅샷(일반 SELECT)으로 읽는다. 스냅샷을 만든 뒤 다른 트랜잭션이 커밋해도 이 트랜잭션은 계속 AVAILABLE로 본다. 그런데 `update schedule_seat ... where id=?`에는 `status = 'AVAILABLE'` 조건이 없고, 잠금 읽기(현재 읽기)인 FK 검사는 상태를 보지 않는다. 그래서 이미 RESERVED가 된 행을 다시 RESERVED로 덮어쓰며 성공하고, 예매 행도 함께 커밋된다.
  3. 중복이 생기려면 한 요청이 교착 구간에 같이 들어가지 못하고, 앞선 요청이 커밋한 뒤에야 INSERT·UPDATE에 도달해야 한다. 두 요청이 거의 같이 도착하는 2명 시나리오에서는 교착으로 한쪽이 죽어 중복이 안 생기고, 요청이 많아질수록 이런 타이밍이 늘어난다. 이 타이밍 설명은 결과와 일치하지만 요청별 커밋 시각까지 추적해 증명하지는 않았다.
- **확인 방법:**
  - 실패에 MySQL 에러 코드를 붙여 집계했다. 10명 × 5라운드, 2명 × 5라운드의 실패가 모두 1213이었다.
  - `innodb_print_all_deadlocks=ON`으로 교착 기록을 읽었다. 대기 중인 트랜잭션이 모두 `schedule_seat` PRIMARY의 같은 행에 `lock mode S`를 가진 채 `lock_mode X ... waiting`이었고, 대기 쿼리는 `update schedule_seat ... where id=1`이었다. 행 값은 아직 `AVAILABLE`이었다.
  - Hibernate SQL 로그로 한 스레드의 쿼리 순서를 확인했다 (위 순서).
  - 서비스 SQL을 순서를 고정해 직접 실행했다. 실험 1(갱신 손실): T2가 AVAILABLE 스냅샷을 만든 뒤 T1이 예매·커밋하고, T2가 이어서 INSERT·UPDATE하면 두 UPDATE 모두 1행을 바꾸고 CONFIRMED가 2건이 된다. `and status='AVAILABLE'` 조건을 붙이면 T2의 UPDATE가 0행을 바꿔 손실을 알아챌 수 있다(실험은 0행이어도 커밋해서 2건이 남았다. 실제 코드는 이때 롤백해야 한다). 실험 2(교착): 두 트랜잭션이 모두 `reservation_seat`를 INSERT한 뒤 UPDATE하면 한쪽은 커밋, 한쪽은 1213이 된다.
  - 환경: MySQL 8.4, `transaction_isolation=REPEATABLE-READ`, `innodb_deadlock_detect=ON`, `innodb_lock_wait_timeout=50`.
- **해결 방향:** 두 원인을 각 방식이 어떻게 막는지가 비교의 기준이다 (아래는 분석에서 나온 예상이고, 각 이슈에서 측정으로 확인한다).

  | 방식 | 갱신 손실 | 교착 (S → X) | 예상 |
  |---|---|---|---|
  | 비관적 락 (#40) | 막음. `FOR UPDATE`가 최신 값을 읽는다 | 막음. X를 먼저 잡아 업그레이드가 없다 | 중복 0, 교착 0, 대기 시간이 늘어남 → **#40에서 확인: 2·10·50명 × 20라운드 모두 중복 0·교착 0** |
  | 낙관적 락 (#41) | 막음. UPDATE 조건에 version이 붙어 0행이면 예외 | **그대로 남음.** FK의 S 락 후 X 요구는 같다 | 중복 0, 교착 실패는 남을 수 있음. 409로 바꾸거나 재시도 필요 → **#41에서 확인: 중복 0, 교착은 락 없음과 같은 수준으로 남음 (10명 라운드 요청의 약 83%, 50명은 약 92%)** |
  | Redis 분산락 (#43) | 막음. DB에 한 번에 한 요청만 들어간다 | 막음 | 중복 0, 교착 0. 락을 커밋 뒤에 풀어야 함 → **#43에서 확인: 2·10·50명 × 20라운드 모두 중복 0·교착 0, 락은 `@Transactional` 바깥에서 잡고 커밋 뒤에 풂** |
- **배운 점:** `CannotAcquireLockException`은 이름만으로 원인을 알 수 없다. 에러 코드(1213/1205)와 교착 기록을 봐야 한다. 그리고 "중복 예매"와 "락 오류"는 한 문제의 두 얼굴이 아니라 따로 막아야 하는 별개의 문제다. 상태 변경 UPDATE에 조건이 없으면, 읽기가 맞아도 쓰기 시점에 상태를 다시 확인하지 않는다.

### k6의 TPS가 실제보다 훨씬 낮게 나옴 (#46, #47)
- **증상:** k6 spread(동시 50명)가 "약 54 req/s"로 나왔고, 이 값이 낮은 이유를 DB 커넥션 풀(10개)로 추정해 문서에 적었다.
- **원인:** k6의 `http_reqs` rate는 `setup()`(회원 가입·로그인 BCrypt, 수십 초)을 포함한 전체 실행 시간으로 나눈 값이다. 실제 부하는 마지막 10초 안에 몰려 있었다.
- **확인 방법:** Prometheus에서 서버가 받은 요청 시계열(`rate(http_server_requests_seconds_count[6s])`)과 `process_cpu_usage`를 봤다. 앞 40초는 CPU 35%(BCrypt), 부하 구간은 초당 400건 이상이었다.
- **해결:** 스크립트가 첫 예매 요청~마지막 예매 요청 구간으로 TPS를 계산한다. 같은 시나리오의 실제 값은 풀 10에서 199~209 req/s, 풀 50에서 419 req/s였다 ([docs/load-test.md](docs/load-test.md)).
- **배운 점:** 측정 도구가 낸 숫자도 다른 쪽(서버 지표)과 대조해야 한다. 모니터링을 먼저 만들지 않았다면 틀린 해석("풀 때문에 54 req/s")이 그대로 남을 뻔했다. 풀이 병목이라는 결론 자체는 pending 40이라는 지표로 다시 확인했다.

---

## 13. ADR (아키텍처 결정 기록)

### ADR-000. 모놀리식으로 처음부터 다시 시작한다
- **상황:** 이전에 MSA(Kafka, Saga, Redisson, K8s) 기반 티켓 예매 프로젝트를 만든 경험이 있다.
- **결정:** 이번에는 모놀리식 MVP로 시작해서, 측정으로 확인된 문제가 생길 때만 구조를 바꾼다.
- **이유:** 처음부터 MSA로 만들면 "왜 그 구조가 필요한지"를 수치로 보여줄 수 없다. 진화 과정과 개선 전후 수치를 남기는 것이 목적이다.

### ADR-001. 좌석은 회차 단위로 관리한다
- **결정:** 좌석을 `schedule_seat`(회차별 좌석)로 두고, 회차를 만들 때 좌석을 함께 생성한다. 공연장(Venue)은 별도 도메인으로 분리하지 않는다.
- **이유:** 같은 좌석이라도 회차마다 판매 상태가 다르다. 공연장 재사용은 필요해질 때 분리한다.

### ADR-002. MVP에서는 락 없이 예매를 구현한다
- **결정:** 동시성 제어 없이 구현하고, 2개월차에 테스트로 중복 예매를 재현한 뒤 해결 방식을 비교한다.
- **이유:** 문제를 직접 재현하고 측정해야 해결 방식별 차이를 수치로 설명할 수 있다.
- **재현 결과 (#37):** 같은 좌석에 동시 10명이 요청하면 20라운드 중 10~15라운드, 50명이면 19라운드에서 CONFIRMED 예매가 2건 이상 생겼다. 조건과 수치는 [11장](#11-성능-측정-기록)에 있다.
- **원인 (#45):** 교착(S → X 락 업그레이드)과 갱신 손실이 따로 있다. [12장 트러블슈팅](#12-트러블슈팅)에 기록했다.
- **적용 (#43):** `redis`는 요청이 트랜잭션을 열기 전에 좌석별 Redisson 락(`lock:schedule-seat:{id}`, id 오름차순)을 잡고 커밋이 끝난 뒤에 푼다 (`ReservationFacade` → `SeatLock` → `ReservationService`). 락 대기 5초(`app.reservation.lock-wait`)를 넘기면 409 `SEAT_BUSY`, 락 유지는 최대 10초(`lock-lease`)다. 락 안의 DB 쿼리는 `none`과 같고, 락이 중복을 막는다. 수치는 [11장](#redis-분산락-43). 운영 서버에 Redis를 올릴지는 ADR-013.
- **적용 (#41):** `optimistic`은 `schedule_seat.version`(V2)을 읽어 두었다가 `UPDATE ... WHERE id=? AND version=?`가 0행이면 재시도 없이 `SEAT_ALREADY_RESERVED`로 실패시킨다. JPA `@Version`은 모든 방식의 UPDATE에 버전 조건을 붙여 `none`·`pessimistic`과 비교할 수 없어 쓰지 않고, 버전 UPDATE를 직접 작성했다. 중복은 0이 되지만 교착 실패는 그대로 남아, 비관적 락처럼 성공 한 명 외에 정상 응답(409)만 돌려주지는 못한다.
- **적용 (#40):** 락은 `app.reservation.lock-strategy`(`pessimistic` 기본, `none`)로 고른다. 비관적 락은 좌석 행을 id 순으로 `FOR UPDATE` 잠그고, 락 대기는 5초(`innodb_lock_wait_timeout`)까지 기다린 뒤 409 `SEAT_BUSY`로 응답한다. 낙관적 락·Redis 분산락도 같은 설정으로 추가해 비교했고, 최종 선택은 ADR-015다 (선택하지 않은 두 방식은 #44에서 지웠다).

### ADR-003. MVP에서는 DB FK 제약을 건다
- **결정:** 연관관계 컬럼에 FK 제약을 건다.
- **이유:** 초기에는 DB 차원의 정합성 보장이 더 중요하다. 5개월차에 서비스를 분리할 때 제거 여부를 다시 결정하고 기록한다.

### ADR-004. 잔여석 수 컬럼을 미리 두지 않는다
- **결정:** 잔여석은 `schedule_seat`에서 COUNT로 계산한다.
- **이유:** 느린지 아직 모른다. 3개월차에 측정한 뒤 필요하면 캐싱이나 카운터 컬럼으로 개선한다.

### ADR-005. MVP에서는 Access Token만 사용한다
- **결정:** JWT Access Token만 발급하고, 리프레시 토큰은 Redis에 저장하는 방식으로 나중에 추가한다.
- **이유:** MVP 범위를 줄이고, 토큰 저장소를 DB 테이블로 만들었다가 다시 옮기는 일을 피한다.
- **변경 (#49):** 처음에는 Redis를 도입하는 2개월차에 하기로 했으나, 6개월 로드맵 시트의 2개월차에 없어 시점을 정하지 않고 미룬다. 토큰 저장소를 Redis로 두는 방침은 그대로다.

### ADR-006. 시간 기준을 Asia/Seoul로 통일한다
- **결정:** JVM(`TimeZone.setDefault`, `user.timezone`), MySQL(컨테이너 `TZ` → `time_zone=SYSTEM`), JDBC URL(`connectionTimeZone`, Connector/J 8의 `serverTimezone` 후속 이름)을 모두 `Asia/Seoul`로 설정한다. 테스트로 JVM과 DB 시각이 일치하는지 검증한다.
- **이유:** 국내 서비스이고, 예매 오픈·마감·취소 기한처럼 시간을 비교하는 정책이 많다. EC2·RDS의 기본값이 UTC라서 설정을 명시하지 않으면 9시간 차이 버그가 생기기 쉽다.

### ADR-007. 외부에는 예매번호를 노출한다
- **결정:** `reservation`에 `reservation_no`를 두고, API에서는 `id` 대신 이 값을 사용한다.
- **이유:** 순차 ID가 노출되면 판매량을 추정하거나 남의 예매를 순서대로 조회하려는 시도가 쉬워진다. 4개월차에 PG 주문번호로도 사용한다.

### ADR-008. 스키마는 Flyway로 관리하고 Hibernate는 검증만 한다
- **결정:** 테이블은 `db/migration`의 Flyway 스크립트로 만들고, `spring.jpa.hibernate.ddl-auto=validate`로 엔티티와 테이블이 맞는지만 검사한다. 테스트는 H2 대신 Testcontainers로 실제 MySQL에서 실행한다.
- **이유:** `ddl-auto`에 맡기면 VARCHAR 길이·인덱스·제약이 코드에 남지 않고, 운영 DB에 그대로 쓸 수 없다. 2개월차 `version` 컬럼, 4개월차 결제 테이블처럼 스키마가 바뀌는 과정이 `V2__...sql` 파일로 그대로 기록되는 것이 이 프로젝트의 목적과도 맞는다. H2는 MySQL 문법·락 동작이 달라 2개월차 동시성 테스트를 신뢰할 수 없다.

### ADR-009. ADMIN 계정은 환경 변수로 시작 시 생성한다
- **상황:** ADMIN은 API로 만들 수 없어 초기 계정이 필요하다. 처음 명세는 Flyway로 넣는 방식이었다.
- **결정:** `ADMIN_EMAIL`, `ADMIN_PASSWORD`가 있을 때만, 그 이메일의 회원이 없으면 시작 시 생성한다. 이미 있는 회원의 권한은 바꾸지 않는다.
- **이유:** 공개 저장소의 마이그레이션에 비밀번호 해시를 남기지 않고, 환경마다 다른 계정을 쓸 수 있다.

### ADR-010. 마감된 공연도 조회는 허용한다
- **상황:** 정책 P9는 `OPEN` 공연만 노출한다고 했고, API 명세는 `CLOSED` 공연도 조회된다고 되어 있었다.
- **결정:** `READY`만 숨긴다. `CLOSED`는 목록·상세·좌석을 조회할 수 있고 예매만 막는다(`bookable=false`). 
- **이유:** 예매가 끝난 공연의 정보는 계속 볼 수 있어야 하고, 링크가 갑자기 404가 되지 않는다.

### ADR-011. 회차 등록 한 번에 만드는 좌석은 10,000석까지
- **결정:** M3 요청 하나로 만들 수 있는 좌석을 10,000석으로 제한한다.
- **이유:** 좌석을 범위로 받기 때문에 숫자 하나를 잘못 적으면 수십억 건을 만들려고 시도해 메모리가 바닥난다.
- **대가:** 10,000석을 넘는 공연장은 등록할 수 없다. 필요해지면 JDBC batch insert 전환과 함께 다시 정한다.

### ADR-012. 1개월차 배포는 EC2 한 대에 앱과 MySQL을 함께 띄운다
- **상황:** AWS 신규 계정은 무료 플랜(크레딧 $100, 6개월)이고, 새 가입 방식의 프로젝트 계정이라 리전이 시드니(ap-southeast-2)로 고정되어 있다. 크레딧이 끝나면 무료 플랜이 끝나 배포도 멈춘다.
- **비용 비교 (시드니 Linux 온디맨드, 월 730시간 기준):**

  | 구성 | 월 비용 | $100로 유지 |
  |---|---|---|
  | EC2 t4g.small + MySQL 컨테이너 | 약 $21 (인스턴스 $15.5 + 퍼블릭 IPv4 $3.7 + EBS gp3 20GB 약 $2) | 약 4.7개월 |
  | EC2 t4g.small + RDS db.t4g.micro | 약 $35 이상 (위 + RDS 인스턴스·스토리지) | 약 3개월 이하 |

  t4g.small $0.0212/h는 EC2 시작 화면에 표시된 값이다 (2026-12-16). 처음에는 외부 가격 사이트의 $0.0168/h로 계산했는데 콘솔 값과 26% 달랐다. RDS·EBS 단가는 아직 콘솔에서 확인하지 않은 추정치이고, 실제 청구액을 보고 갱신한다.
- **결정:** EC2 t4g.small 한 대에 `compose.prod.yaml`로 앱과 MySQL 8.4를 띄운다. MySQL 포트는 외부에 열지 않는다. RDS는 2개월차 이후 측정 기간에만 만들어 컨테이너 MySQL과 비교하고, 끝나면 스냅샷을 남기고 삭제한다.
- **이유:** RDS를 상시 두면 크레딧이 3개월 만에 끝난다. 1개월차 목표는 배포 URL과 운영 환경 분리이고, 성능 측정은 같은 리전 안에서 하면 리전 거리와 무관하다.
- **대가:** 서버 한 대라 장애 시 서비스 전체가 멈추고(고가용성 없음), DB 백업·복구를 직접 해야 한다. 한국에서 접속하면 서울 리전보다 왕복 지연이 크다. 단일 구성도 계속 켜 두면 크레딧이 약 4.7개월에 끝나므로, 쓰지 않는 기간에는 인스턴스를 중지한다 (중지 중에는 EBS 요금만 남는다).
- **다시 정할 때:** 측정에서 DB와 앱이 자원을 다투는 것이 확인되거나, 크레딧·플랜 조건이 바뀌면 RDS 분리를 다시 검토한다.

### ADR-013. Redis는 로컬·테스트에만 두고 운영 서버에는 올리지 않는다
- **상황:** #43에서 Redis 분산락을 도입한다. 운영 서버(EC2 t4g.small 한 대, ADR-012)에 Redis 컨테이너를 같이 올릴지 정해야 한다.
- **결정:** `compose.yaml`(로컬)과 Testcontainers에만 Redis를 둔다. `compose.prod.yaml`에는 추가하지 않고, 운영 기본값은 `pessimistic`을 유지한다. Redis 연결과 락 빈은 `app.reservation.lock-strategy=redis`일 때만 만들어져서, 기본 설정의 운영 앱은 Redis 없이 뜬다.
- **이유:** 방식 비교(#44)와 부하 측정(#46)이 끝나기 전에는 운영에서 쓸 방식이 정해지지 않았다. 같은 서버에 메모리를 나눠 쓰는 컨테이너를 하나 더 두면 측정 조건도 흔들린다. 선택된 방식이 Redis라면 #44에서 이 결정을 바꾸고 운영에 올린다.
- **함께 정한 것:** 락 대기는 DB 락 대기와 같은 5초, 응답은 같은 `SEAT_BUSY` 409. 락 유지 10초는 평소 예매 시간(수십 ms)보다 충분히 길게 잡았고, 만료를 늘려 주는 워치독은 쓰지 않았다(락이 영원히 남는 대신 만료 뒤 중복 위험이 있다는 점은 위 11장에 적었다).
- **변경 (#44):** ADR-015에서 Redis 분산락을 선택하지 않아 compose·테스트·의존성에서도 Redis를 지웠다. 이 ADR의 "운영에 올리지 않는다"는 결론은 그대로이고, Redis는 리프레시 토큰이나 3개월차 대기열에서 필요해질 때 다시 도입한다.

### ADR-014. 모니터링(Prometheus·Grafana)은 로컬에만 두고 운영 서버에는 올리지 않는다
- **상황:** #47에서 지표 수집과 대시보드를 만든다. 운영 서버(EC2 t4g.small 2GB, ADR-012)에 올릴지 정해야 한다.
- **결정:** `compose.yaml`의 `monitoring` profile(로컬)에만 두고, 운영 프로필은 `/actuator/prometheus`를 노출하지 않는다 (`health`만). 운영 서버에는 Prometheus·Grafana를 올리지 않는다.
- **이유:** 이미 앱 + MySQL이 2GB에서 메모리를 나눠 쓴다 (MySQL 640MB 제한). Prometheus·Grafana를 더하면 방식 비교 측정의 조건이 흔들리고, 운영은 데모 계정만 쓰는 HTTP 서버라 상시 관측의 이득이 작다. 지표 엔드포인트를 인증 없이 공개하는 것도 피한다.
- **대시보드 보관:** 대시보드는 JSON 파일(`monitoring/grafana/dashboards/`)로 저장소에 두고 provisioning으로 자동 로드한다. 화면에서 고친 것은 사라지므로 JSON을 고치고 PR에 남긴다.
- **다시 정할 때:** 운영에서 장애 원인을 사후에 봐야 할 일이 생기면, 별도 인스턴스나 매니지드 서비스로 분리해 검토한다.

### ADR-015. 중복 예매는 비관적 락(`FOR UPDATE`)으로 막는다
- **상황:** #37~#43에서 비관적 락, 낙관적 락, Redis 분산락을 구현하고 #44에서 같은 조건으로 비교했다 ([11장](#락-방식-비교-44)).
- **결정:** 운영 기본값은 `pessimistic`(좌석 행을 id 순으로 `SELECT ... FOR UPDATE`, 락 대기 5초, 초과 시 409 `SEAT_BUSY`)으로 유지한다.
- **이유:**
  - 세 방식 모두 중복을 0으로 막았다. 차이는 그 밖에서 났다.
  - 낙관적 락은 교착이 그대로 남아 실패 응답의 약 17%가 `SEAT_BUSY`가 된다. 사용자에게는 "이미 예약됨"이 정확한 답인데 "다시 시도"가 간다.
  - Redis 분산락은 같은 정합성에 hot-seat p95가 약 2.6배(522 대 197ms)였고, Redis라는 장애 지점과 운영 비용(ADR-013)이 늘어난다. 얻는 것(커넥션을 쥐지 않고 대기)은 이 부하에서 측정되지 않았다.
  - 평소 처리량(spread)은 네 방식이 구분되지 않았다. 병목은 락이 아니라 커넥션 풀이었다.
  - 비관적 락은 추가 구성요소 없이 DB 하나로 끝나고, 응답이 가장 단순하다.
- **대가:** 락을 쥔 동안 DB 커넥션을 점유하므로, 한 좌석에 수백 명 이상이 몰리면 풀이 포화될 수 있다. 이 규모는 측정하지 못했다.
- **다시 정할 때:** (1) 동시 접속이 수백 명 이상으로 늘어 hot-seat에서 풀 pending이 쌓이거나, (2) 앱 인스턴스를 여러 대로 늘려 DB 밖의 조율이 필요하거나, (3) 3개월차 대기열 도입으로 DB로 들어오는 요청 수를 앞단에서 제한하는 구조가 되면 Redis를 다시 비교한다.
- **선택하지 않은 방식의 코드 (#44):** 비교가 재현되도록 태그 `lock-comparison`을 남기고, 낙관적 락(`reserveIfVersionMatches`, `schedule_seat.version` 컬럼은 V3로 제거)과 Redis 분산락(`ReservationFacade`, `SeatLock`, Redisson 의존성, compose의 Redis)을 지웠다. `none`은 비교 기준선이라 남긴다 (`app.reservation.lock-strategy`는 `pessimistic`·`none` 두 가지).

---

## 14. 진행 현황

- [x] 1주차: 요구사항 정의
- [x] 1주차: ERD 설계
- [x] 1주차: GitHub 저장소·브랜치 전략·커밋 컨벤션
- [x] 2주차: REST API 명세
- [x] 2주차: Spring Boot 프로젝트 세팅 (JPA·MySQL·Docker Compose·Flyway)
- [x] 2주차: 회원가입·로그인 (Spring Security·JWT)
- [x] 공연·회차·좌석 조회 API
- [x] 관리자 공연·회차 등록 API
- [x] 예매 생성·취소 API (락 없이 기본 구현)
- [x] 전역 예외 처리 (모든 에러를 Problem Details 형식으로)
- [x] GitHub Actions CI (PR마다 빌드·테스트)
- [x] 클라우드 배포 (AWS EC2 한 대 + Docker Compose, ADR-012)
- [x] Swagger UI 공개 (springdoc)
- [x] 1개월차 회고 → [docs/retrospective/month-1.md](docs/retrospective/month-1.md)
- [x] 2개월차: 중복 예매 재현 → 원인 분석 → 비관적 락·낙관적 락·Redis 분산락 비교 → 비관적 락 선택 (ADR-015)
- [x] 2개월차: k6 부하 테스트 시나리오 → [docs/load-test.md](docs/load-test.md)
- [x] 2개월차: Prometheus·Grafana 모니터링 (로컬 전용) → [docs/monitoring.md](docs/monitoring.md)
- [x] 2개월차: 블로그 1편 → [같은 좌석이 두 번 팔렸다: 좌석 예매 동시성 제어 비교](https://blog.naver.com/item9009/224532395713) (#48)
