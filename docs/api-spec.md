# REST API 명세 (v1 · MVP)

> 1개월차 모놀리식 MVP 기준 명세입니다. 기능이 진화하면 이 문서도 함께 갱신하고, 변경 이유는 ADR에 남깁니다.
> 정책 번호(P1~P9)와 ADR 번호는 README를 따릅니다.
> 실행 중인 서버의 Swagger UI(`/swagger-ui.html`)는 코드에서 생성되며, 각 API 요약에 이 문서의 번호(A1, P1, R1, M1 ...)를 붙여 둡니다.

---

## 1. 공통 규칙

### 1.1 URL

| 규칙 | 내용 | 예시 |
|---|---|---|
| 접두사 | 모든 API는 `/api/v1`으로 시작 | `/api/v1/performances` |
| 자원 이름 | 복수형 명사, 소문자, 단어 구분은 `-` | `/schedules/{scheduleId}/seats` |
| 관리자 API | `/api/v1/admin/**`로 분리해 권한 설정을 한 곳에서 처리 | `/api/v1/admin/performances` |
| 상태 변경 | CRUD로 표현하기 어려운 행위는 하위 동사 자원으로 표현 | `POST /reservations/{no}/cancel` |
| 식별자 | 내부 PK를 쓰되, **예매는 `reservationNo`만 외부에 노출** (ADR-007) | `/reservations/R20261220-7K3M9Q` |

### 1.2 요청·응답 형식

- `Content-Type: application/json; charset=UTF-8`
- 필드 이름은 **camelCase** (DB는 snake_case, JPA가 변환)
- 날짜·시간은 ISO-8601, **Asia/Seoul 기준이며 오프셋은 붙이지 않음** (ADR-006)
  - 날짜: `2026-12-20`
  - 일시: `2026-12-20T19:00:00`
- 금액은 원 단위 정수 (`int`)
- 상태값은 Enum 이름 그대로 문자열로 주고받음 (`"CONFIRMED"`)
- 성공 응답은 **봉투(`{ success, data }`) 없이 자원을 그대로** 반환합니다. 성공 여부는 HTTP 상태 코드로 판단합니다.

### 1.3 인증

- 로그인으로 받은 JWT Access Token을 헤더에 담아 보냅니다. (ADR-005: MVP는 Access Token만 사용)
  ```
  Authorization: Bearer {accessToken}
  ```
- 각 API의 **권한** 표기
  - `공개`: 토큰 없이 호출 가능
  - `USER`: 로그인한 회원 (ADMIN도 호출 가능)
  - `ADMIN`: 관리자만

### 1.4 HTTP 상태 코드

| 코드 | 언제 쓰는가 |
|---|---|
| 200 OK | 조회, 상태 변경 성공 |
| 201 Created | 생성 성공. `Location` 헤더에 생성된 자원 URL |
| 204 No Content | 응답 본문이 필요 없는 성공 (MVP에서는 사용 안 함) |
| 400 Bad Request | 입력 형식 오류, 값 검증 실패 |
| 401 Unauthorized | 토큰 없음·만료·위조, 로그인 실패 |
| 403 Forbidden | 로그인은 했지만 권한 없음 (USER가 관리자 API 호출) |
| 404 Not Found | 자원 없음, **또는 남의 예매 조회** (존재 여부를 숨기기 위해 403 대신 404) |
| 409 Conflict | 입력은 올바르지만 **현재 상태나 정책 때문에** 처리할 수 없음 (이미 예매된 좌석, 한도 초과, 오픈 전 등) |
| 500 Internal Server Error | 서버 오류. 내부 메시지는 노출하지 않음 |

> **400과 409 구분 기준:** 요청만 보고 틀렸다고 판단할 수 있으면 400, DB의 현재 상태를 봐야 거절 사유를 알 수 있으면 409입니다.
> 예) 좌석 5개 요청(P2) → 400 / 이미 3석 예매한 회원이 2석 추가 요청(P3) → 409

### 1.5 에러 응답

Spring 6부터 기본 지원하는 **RFC 9457 Problem Details** 형식을 따르고, 클라이언트가 분기할 수 있도록 `code`를 추가합니다.

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "이미 예매된 좌석이 포함되어 있습니다.",
  "instance": "/api/v1/reservations",
  "code": "SEAT_ALREADY_RESERVED",
  "timestamp": "2026-12-20T20:00:00.123"
}
```

입력 검증 실패(400)일 때는 필드별 오류를 함께 내려줍니다.

```json
{
  "status": 400,
  "detail": "입력값이 올바르지 않습니다.",
  "code": "INVALID_INPUT",
  "errors": [
    { "field": "email", "reason": "이메일 형식이 아닙니다." },
    { "field": "scheduleSeatIds", "reason": "1개 이상 4개 이하로 선택해야 합니다." }
  ]
}
```

- `detail`은 사용자에게 그대로 보여 줘도 되는 문장으로 씁니다.
- 스택 트레이스, SQL, 클래스 이름은 절대 응답에 넣지 않습니다.
- 구현: `@RestControllerAdvice` + `ErrorCode` enum + `BusinessException` 하나로 처리합니다.
- **어디서 난 에러든 같은 형식**으로 응답합니다.
  - 비즈니스 예외, 입력 검증 실패: `GlobalExceptionHandler`
  - Spring MVC가 처리하는 예외(없는 URL, 지원하지 않는 메서드·Content-Type, JSON 형식 오류 등): 상태 코드에 맞는 코드로 바꿔 응답. 따로 정하지 않은 4xx는 `INVALID_INPUT`, 5xx는 `INTERNAL_ERROR`
  - 필터 단계의 401/403: Spring Security 핸들러가 `GlobalExceptionHandler`로 넘김
  - 컨트롤러에 닿기 전에 난 에러(방화벽이 거절한 URL, 필터 예외 등): Spring Boot 기본 `/error` 응답 대신 `ProblemErrorController`가 응답

### 1.6 페이지네이션

목록 조회는 offset 방식을 씁니다. (3개월차 쿼리 튜닝 때 커서 방식과 비교 측정 예정)

| 파라미터 | 기본값 | 설명 |
|---|---|---|
| `page` | `0` | 0부터 시작 |
| `size` | `20` | 최대 `100`. 초과하면 100으로 고정 |
| `sort` | API마다 다름 | `필드,방향` 형식. 예: `bookingOpenAt,desc` |

응답은 Spring `Page`를 그대로 직렬화하지 않고, 필요한 필드만 담은 공통 DTO로 감쌉니다. (`Page` 직렬화 구조는 Spring 버전에 따라 바뀌기 때문)

```json
{
  "content": [ ... ],
  "page": 0,
  "size": 20,
  "totalElements": 42,
  "totalPages": 3,
  "hasNext": true
}
```

---

## 2. 엔드포인트 목록

| # | 메서드 | URL | 설명 | 권한 | 관련 정책 |
|---|---|---|---|---|---|
| **회원·인증** | | | | | |
| A1 | POST | `/api/v1/members` | 회원가입 | 공개 | |
| A2 | POST | `/api/v1/auth/login` | 로그인 (토큰 발급) | 공개 | ADR-005 |
| A3 | GET | `/api/v1/members/me` | 내 정보 조회 | USER | |
| **공연·회차·좌석 조회** | | | | | |
| P1 | GET | `/api/v1/performances` | 공연 목록 | 공개 | P9 |
| P2 | GET | `/api/v1/performances/{performanceId}` | 공연 상세 (좌석 등급·가격 포함) | 공개 | P9 |
| P3 | GET | `/api/v1/performances/{performanceId}/schedules` | 회차 목록 (회차별 잔여석) | 공개 | ADR-004 |
| P4 | GET | `/api/v1/schedules/{scheduleId}/seats` | 좌석 배치도 + 등급별 잔여석 | 공개 | ADR-004 |
| **예매** | | | | | |
| R1 | POST | `/api/v1/reservations` | 예매 | USER | P2~P9 |
| R2 | GET | `/api/v1/members/me/reservations` | 내 예매 목록 | USER | |
| R3 | GET | `/api/v1/reservations/{reservationNo}` | 예매 상세 | USER (본인) | ADR-007 |
| R4 | POST | `/api/v1/reservations/{reservationNo}/cancel` | 예매 취소 | USER (본인) | P6 |
| **관리자** | | | | | |
| M1 | POST | `/api/v1/admin/performances` | 공연 등록 (좌석 등급 포함) | ADMIN | |
| M2 | PATCH | `/api/v1/admin/performances/{performanceId}/status` | 공연 공개 상태 변경 | ADMIN | P9 |
| M3 | POST | `/api/v1/admin/performances/{performanceId}/schedules` | 회차 등록 (회차별 좌석 일괄 생성) | ADMIN | ADR-001 |

> MVP에 넣지 않은 것: 회원 정보 수정·탈퇴, 공연·회차 수정·삭제, 토큰 재발급, 결제. 필요해지는 시점에 추가합니다.

---

## 3. 상세 명세

### A1. 회원가입

`POST /api/v1/members` · 공개

**Request**
```json
{
  "email": "minsu@example.com",
  "password": "Passw0rd!",
  "name": "한민수"
}
```

| 필드 | 타입 | 필수 | 검증 |
|---|---|---|---|
| email | string | O | 이메일 형식, 최대 255자 |
| password | string | O | 8~20자, 영문·숫자·특수문자 각 1개 이상. 공백·한글 등 ASCII 밖의 문자 불가 |
| name | string | O | 1~50자 |

**Response** `201 Created` · `Location: /api/v1/members/me`
```json
{
  "memberId": 1,
  "email": "minsu@example.com",
  "name": "한민수"
}
```

- 가입한 회원의 권한은 항상 `USER`. ADMIN은 API로 만들 수 없고, 환경 변수 `ADMIN_EMAIL`·`ADMIN_PASSWORD`가 있으면 시작할 때 생성합니다. (ADR-009)
- 비밀번호는 BCrypt로 해시해서 저장합니다.

**Errors:** `INVALID_INPUT`(400), `MEMBER_EMAIL_DUPLICATED`(409)

---

### A2. 로그인

`POST /api/v1/auth/login` · 공개

**Request**
```json
{
  "email": "minsu@example.com",
  "password": "Passw0rd!"
}
```

**Response** `200 OK`
```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 3600
}
```

- `expiresIn`은 초 단위. MVP는 1시간으로 두고, 만료되면 다시 로그인합니다. (리프레시 토큰은 시점 미정, ADR-005)
- 이메일이 없을 때와 비밀번호가 틀렸을 때 **같은 에러**를 반환합니다. 가입된 이메일인지 알아내는 것을 막기 위해서입니다.

**Errors:** `INVALID_INPUT`(400), `AUTH_INVALID_CREDENTIALS`(401)

---

### A3. 내 정보 조회

`GET /api/v1/members/me` · USER

**Response** `200 OK`
```json
{
  "memberId": 1,
  "email": "minsu@example.com",
  "name": "한민수",
  "role": "USER"
}
```

**Errors:** `AUTH_UNAUTHORIZED`(401)

---

### P1. 공연 목록

`GET /api/v1/performances?status=OPEN&page=0&size=20&sort=bookingOpenAt,desc` · 공개

| 파라미터 | 필수 | 설명 |
|---|---|---|
| status | X | `OPEN`, `CLOSED`. 생략하면 둘 다 |
| page, size, sort | X | 공통 규칙. 기본 정렬 `bookingOpenAt,desc`. 정렬 가능한 필드는 `bookingOpenAt`, `startDate`, `title` (그 외는 400) |

**Response** `200 OK`
```json
{
  "content": [
    {
      "performanceId": 10,
      "title": "겨울 팝업 콘서트",
      "venueName": "블루스퀘어 홀",
      "startDate": "2026-12-20",
      "endDate": "2026-12-31",
      "bookingOpenAt": "2026-12-14T20:00:00",
      "status": "OPEN",
      "minPrice": 99000
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "hasNext": false
}
```

- `READY`(준비 중) 공연은 목록에 나오지 않습니다. (P9)
- `status=READY`는 400 `INVALID_INPUT`입니다.
- `minPrice`: 좌석 등급 중 최저가(등급이 없으면 `null`). 목록 화면의 "99,000원~" 표시용입니다.

---

### P2. 공연 상세

`GET /api/v1/performances/{performanceId}` · 공개

**Response** `200 OK`
```json
{
  "performanceId": 10,
  "title": "겨울 팝업 콘서트",
  "venueName": "블루스퀘어 홀",
  "startDate": "2026-12-20",
  "endDate": "2026-12-31",
  "runningMinutes": 120,
  "bookingOpenAt": "2026-12-14T20:00:00",
  "status": "OPEN",
  "seatGrades": [
    { "seatGradeId": 1, "name": "VIP", "price": 154000 },
    { "seatGradeId": 2, "name": "R", "price": 132000 },
    { "seatGradeId": 3, "name": "S", "price": 99000 }
  ]
}
```

**Errors:** `PERFORMANCE_NOT_FOUND`(404) — 없는 공연이거나 `READY` 상태

---

### P3. 회차 목록

`GET /api/v1/performances/{performanceId}/schedules` · 공개

**Response** `200 OK` (회차는 공연당 수십 개 이하라 페이지네이션 없이 배열로 반환)
```json
[
  {
    "scheduleId": 100,
    "startAt": "2026-12-20T19:00:00",
    "totalSeats": 1000,
    "remainingSeats": 312,
    "bookable": true
  }
]
```

- `remainingSeats`: `schedule_seat`에서 `AVAILABLE`을 COUNT (ADR-004). 3개월차 측정 대상입니다.
- `bookable`: 지금 예매 가능한지. 오픈 전(P4), 시작 1시간 전 이후(P8), 공연 `CLOSED`(P9)면 `false`. 화면에서 버튼을 비활성화하는 용도이고, **최종 판단은 예매 API에서 다시 검증**합니다.
- 정렬: `startAt` 오름차순

**Errors:** `PERFORMANCE_NOT_FOUND`(404)

---

### P4. 좌석 배치도

`GET /api/v1/schedules/{scheduleId}/seats` · 공개

**Response** `200 OK`
```json
{
  "scheduleId": 100,
  "performanceId": 10,
  "startAt": "2026-12-20T19:00:00",
  "grades": [
    { "seatGradeId": 1, "name": "VIP", "price": 154000, "totalSeats": 100, "remainingSeats": 0 },
    { "seatGradeId": 2, "name": "R", "price": 132000, "totalSeats": 300, "remainingSeats": 12 },
    { "seatGradeId": 3, "name": "S", "price": 99000, "totalSeats": 600, "remainingSeats": 300 }
  ],
  "seats": [
    { "scheduleSeatId": 5001, "section": "A", "seatRow": "1", "seatNumber": 1, "seatGradeId": 1, "status": "RESERVED" },
    { "scheduleSeatId": 5002, "section": "A", "seatRow": "1", "seatNumber": 2, "seatGradeId": 1, "status": "RESERVED" }
  ]
}
```

- 회차 하나의 좌석은 1,000석 정도라 페이지 없이 한 번에 반환합니다. 비기능 목표 **p95 ≤ 200ms**의 측정 대상이고, 오픈 시점에 가장 많이 호출되는 API입니다.
- 좌석마다 등급 이름·가격을 반복하지 않고 `grades`를 따로 두어 응답 크기를 줄였습니다.
- 정렬: `section`, `seatRow`, `seatNumber` 오름차순. `seatRow`는 문자열 길이를 먼저 비교해 `2`가 `10`보다 앞에 옵니다.
- `READY` 공연의 회차는 `SCHEDULE_NOT_FOUND`(404)입니다.

**Errors:** `SCHEDULE_NOT_FOUND`(404)

---

### R1. 예매

`POST /api/v1/reservations` · USER

**Request**
```json
{
  "scheduleId": 100,
  "scheduleSeatIds": [5101, 5102]
}
```

| 필드 | 타입 | 필수 | 검증 |
|---|---|---|---|
| scheduleId | long | O | |
| scheduleSeatIds | long[] | O | 1~4개 (P2), 중복 ID 불가 |

**Response** `201 Created` · `Location: /api/v1/reservations/R20261220-7K3M9Q`
```json
{
  "reservationNo": "R20261220-7K3M9Q",
  "status": "CONFIRMED",
  "performanceTitle": "겨울 팝업 콘서트",
  "scheduleStartAt": "2026-12-20T19:00:00",
  "seats": [
    { "section": "B", "seatRow": "3", "seatNumber": 7, "gradeName": "R", "price": 132000 },
    { "section": "B", "seatRow": "3", "seatNumber": 8, "gradeName": "R", "price": 132000 }
  ],
  "totalPrice": 264000,
  "confirmedAt": "2026-12-14T20:00:01"
}
```

**검증 순서** (싼 검증부터, DB를 덜 건드리는 순서)

| 순서 | 검증 | 실패 시 |
|---|---|---|
| 1 | 좌석 수 1~4개, 중복 ID 없음 (P2) | `INVALID_INPUT` 400 / `RESERVATION_SEAT_COUNT_EXCEEDED` 400 |
| 2 | 회차 존재 (`READY` 공연의 회차는 노출하지 않으므로 없는 것으로 봄, P9) | `SCHEDULE_NOT_FOUND` 404 |
| 3 | 공연이 `OPEN` (P9). 여기서 걸리는 것은 `CLOSED` 공연 | `PERFORMANCE_NOT_OPEN` 409 |
| 4 | 현재 시각 ≥ `booking_open_at` (P4) | `BOOKING_NOT_OPENED` 409 |
| 5 | 현재 시각 < 회차 시작 1시간 전 (P8) | `BOOKING_CLOSED` 409 |
| 6 | 좌석이 모두 이 회차 소속. 이때 좌석 행을 `FOR UPDATE`로 잠그고 읽는다 (#40) | `SEAT_NOT_IN_SCHEDULE` 400 / `SEAT_BUSY` 409 |
| 7 | 이 회차 내 기존 `CONFIRMED` 좌석 수 + 요청 수 ≤ 4 (P3) | `RESERVATION_MEMBER_LIMIT_EXCEEDED` 409 |
| 8 | 좌석이 모두 `AVAILABLE` (P7) | `SEAT_ALREADY_RESERVED` 409 |
| 9 | 좌석 상태 `RESERVED` 변경 + 예매·예매좌석 저장 (**같은 트랜잭션**) | |

- 동시 요청은 6번에서 좌석 행을 잠가(비관적 락, #40) 한 요청씩 처리합니다. 먼저 잠근 요청이 커밋한 뒤에야 다음 요청이 읽으므로, 나중 요청은 8번에서 `SEAT_ALREADY_RESERVED`가 됩니다. 락 방식은 `app.reservation.lock-strategy`로 바꿀 수 있고 `none`이면 중복 예매가 생깁니다 (ADR-002, 방식 비교는 #44).
- `optimistic`이면 락 없이 읽고, 9번에서 읽은 `version`과 같을 때만 좌석을 바꿉니다(`schedule_seat.version`). 그 사이 다른 요청이 같은 좌석을 바꿨다면 재시도하지 않고 `SEAT_ALREADY_RESERVED`로 실패합니다 (#41).
- `redis`이면 요청이 트랜잭션을 시작하기 전에 좌석별 Redis 락(좌석 id 순)을 잡고, 커밋이 끝난 뒤에 풉니다. DB에서는 잠그지 않습니다 (#43).
- 락을 5초 안에 얻지 못하거나 교착으로 롤백되면 `SEAT_BUSY` 409입니다. 서버 오류가 아니라 잠시 뒤 다시 시도하면 성공할 수 있는 상태입니다.
- 가격은 요청에서 받지 않고 서버에서 등급 가격으로 계산해 `reservation_seat.price`에 스냅샷으로 저장합니다.
- 상태는 즉시 `CONFIRMED` (P5). 4개월차에 `PENDING`으로 바뀌면 응답의 `status`만 달라지고 URL은 그대로 둡니다.
- `reservationNo` 형식: `R` + 회차 날짜(`yyyyMMdd`) + `-` + 영문 대문자·숫자 6자리 랜덤. 혼동되는 문자(0, O, 1, I)는 제외. UNIQUE 충돌 시 재생성합니다.

---

### R2. 내 예매 목록

`GET /api/v1/members/me/reservations?status=CONFIRMED&page=0&size=20` · USER

| 파라미터 | 필수 | 설명 |
|---|---|---|
| status | X | `CONFIRMED`, `CANCELLED`. 생략하면 전체 |
| page, size | X | 공통 규칙. 정렬은 예매일시 최신순 고정 |

**Response** `200 OK`
```json
{
  "content": [
    {
      "reservationNo": "R20261220-7K3M9Q",
      "status": "CONFIRMED",
      "performanceTitle": "겨울 팝업 콘서트",
      "venueName": "블루스퀘어 홀",
      "scheduleStartAt": "2026-12-20T19:00:00",
      "seatCount": 2,
      "totalPrice": 264000,
      "confirmedAt": "2026-12-14T20:00:01",
      "cancellable": true
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "hasNext": false
}
```

- `cancellable`: `CONFIRMED`이고 회차 시작 24시간 전보다 이전이면 `true` (P6)
- 목록에서는 좌석 상세를 빼고 개수만 보여 줍니다. N+1을 피하기 위해 fetch join 또는 DTO 조회로 구현합니다.

---

### R3. 예매 상세

`GET /api/v1/reservations/{reservationNo}` · USER (본인)

**Response** `200 OK`
R1 응답에 `venueName`, `cancelledAt`, `cancellable`을 더한 형태입니다.

```json
{
  "reservationNo": "R20261220-7K3M9Q",
  "status": "CANCELLED",
  "performanceTitle": "겨울 팝업 콘서트",
  "venueName": "블루스퀘어 홀",
  "scheduleStartAt": "2026-12-20T19:00:00",
  "seats": [
    { "section": "B", "seatRow": "3", "seatNumber": 7, "gradeName": "R", "price": 132000 }
  ],
  "totalPrice": 132000,
  "confirmedAt": "2026-12-14T20:00:01",
  "cancelledAt": "2026-12-15T10:00:00",
  "cancellable": false
}
```

**Errors:** `RESERVATION_NOT_FOUND`(404) — 없는 예매이거나 **남의 예매**

---

### R4. 예매 취소

`POST /api/v1/reservations/{reservationNo}/cancel` · USER (본인)

**Request** 본문 없음

**Response** `200 OK` — R3과 같은 형식, `status: "CANCELLED"`

- `DELETE`가 아니라 `POST .../cancel`을 쓰는 이유: 예매 기록은 지우지 않고 상태만 바꾸며, 좌석은 `AVAILABLE`로 되돌립니다. 자원이 사라지지 않으므로 DELETE의 의미와 맞지 않습니다.
- 예매 상태 변경과 좌석 상태 복구는 **같은 트랜잭션**에서 처리합니다.
- 일부 좌석만 취소하는 기능은 MVP에서 제외합니다. 예매 단위로만 취소합니다.

**검증 순서**

| 순서 | 검증 | 실패 시 |
|---|---|---|
| 1 | 예매 존재 + 본인 소유 | `RESERVATION_NOT_FOUND` 404 |
| 2 | 상태가 `CONFIRMED` | `RESERVATION_ALREADY_CANCELLED` 409 |
| 3 | 현재 시각 < 회차 시작 24시간 전 (P6) | `CANCEL_PERIOD_EXPIRED` 409 |

---

### M1. 공연 등록

`POST /api/v1/admin/performances` · ADMIN

**Request**
```json
{
  "title": "겨울 팝업 콘서트",
  "venueName": "블루스퀘어 홀",
  "startDate": "2026-12-20",
  "endDate": "2026-12-31",
  "runningMinutes": 120,
  "bookingOpenAt": "2026-12-14T20:00:00",
  "seatGrades": [
    { "name": "VIP", "price": 154000 },
    { "name": "R", "price": 132000 },
    { "name": "S", "price": 99000 }
  ]
}
```

| 필드 | 검증 |
|---|---|
| title | 1~200자 |
| venueName | 1~100자 |
| startDate, endDate | startDate ≤ endDate |
| runningMinutes | 1 이상 |
| bookingOpenAt | startDate 00:00 이전 (같은 시각 허용) |
| seatGrades | 1~20개, name 1~20자·중복 불가(대소문자 무시), price 0 이상 |

**Response** `201 Created` · `Location: /api/v1/performances/10`
P2(공연 상세) 응답과 같은 형식. 등록 직후 상태는 `READY`입니다.

**Errors:** `INVALID_INPUT`(400), `AUTH_FORBIDDEN`(403)

---

### M2. 공연 공개 상태 변경

`PATCH /api/v1/admin/performances/{performanceId}/status` · ADMIN

**Request**
```json
{ "status": "OPEN" }
```

허용하는 전이: `READY → OPEN`, `OPEN → CLOSED`. 그 외(`CLOSED → OPEN` 등)는 거절합니다.

**Response** `200 OK` — P2 응답과 같은 형식

**Errors:** `PERFORMANCE_NOT_FOUND`(404), `INVALID_STATUS_TRANSITION`(409)

---

### M3. 회차 등록

`POST /api/v1/admin/performances/{performanceId}/schedules` · ADMIN

회차를 만들면서 회차별 좌석(`schedule_seat`)을 한 번에 생성합니다. (ADR-001)

**Request**
```json
{
  "startAt": "2026-12-20T19:00:00",
  "seatLayout": [
    { "section": "A", "seatRow": "1", "seatNumberFrom": 1, "seatNumberTo": 20, "gradeName": "VIP" },
    { "section": "B", "seatRow": "1", "seatNumberFrom": 1, "seatNumberTo": 30, "gradeName": "R" }
  ]
}
```

- 좌석을 하나씩 보내지 않고 **열 단위 범위**로 받습니다. 1,000석을 등록할 때 요청이 너무 커지지 않게 하기 위해서입니다.
- `gradeName`은 이 공연에 등록된 등급이어야 합니다. 다른 공연의 등급이 연결되지 않도록 서비스에서 검증합니다. (ERD 설계 포인트)
- `startAt`은 공연 기간(startDate~endDate) 안이어야 합니다.
- 같은 구역·열·번호가 겹치면 거절합니다. 대소문자만 다른 값도 같은 좌석으로 봅니다.
- 한 요청에서 만들 수 있는 좌석은 최대 10,000석, `seatLayout`은 1~1,000개입니다. `seatNumberFrom`은 1 이상이고 `seatNumberTo` 이하여야 합니다. (ADR-011)
- 한 공연에 시작 일시가 같은 회차는 만들 수 없습니다.
- 공개 상태와 관계없이 회차를 등록할 수 있습니다.
- 좌석 1,000건 저장은 JPA `saveAll`로 시작하고, 느리면 JDBC batch insert로 바꾸면서 전후 수치를 기록합니다.

**Response** `201 Created` · `Location: /api/v1/schedules/100/seats`
```json
{
  "scheduleId": 100,
  "startAt": "2026-12-20T19:00:00",
  "totalSeats": 50
}
```

**Errors:** `PERFORMANCE_NOT_FOUND`(404), `SCHEDULE_OUT_OF_PERIOD`(400), `SEAT_GRADE_NOT_IN_PERFORMANCE`(400), `SEAT_DUPLICATED`(400), `SCHEDULE_DUPLICATED`(409), `INVALID_INPUT`(400), `AUTH_FORBIDDEN`(403)

---

## 4. 에러 코드 전체 목록

| 코드 | HTTP | 메시지(detail) | 관련 |
|---|---|---|---|
| `INVALID_INPUT` | 400 | 입력값이 올바르지 않습니다. | |
| `INTERNAL_ERROR` | 500 | 일시적인 오류가 발생했습니다. | |
| `AUTH_UNAUTHORIZED` | 401 | 로그인이 필요합니다. | 토큰 없음·만료·위조 |
| `AUTH_INVALID_CREDENTIALS` | 401 | 이메일 또는 비밀번호가 올바르지 않습니다. | A2 |
| `AUTH_FORBIDDEN` | 403 | 접근 권한이 없습니다. | |
| `API_NOT_FOUND` | 404 | 요청한 API를 찾을 수 없습니다. | 없는 URL |
| `METHOD_NOT_ALLOWED` | 405 | 지원하지 않는 HTTP 메서드입니다. | `Allow` 헤더 포함 |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | 지원하지 않는 Content-Type입니다. | |
| `MEMBER_EMAIL_DUPLICATED` | 409 | 이미 가입된 이메일입니다. | A1 |
| `PERFORMANCE_NOT_FOUND` | 404 | 공연을 찾을 수 없습니다. | |
| `PERFORMANCE_NOT_OPEN` | 409 | 예매할 수 없는 공연입니다. | P9 |
| `INVALID_STATUS_TRANSITION` | 409 | 변경할 수 없는 상태입니다. | M2 |
| `SCHEDULE_NOT_FOUND` | 404 | 회차를 찾을 수 없습니다. | |
| `SCHEDULE_DUPLICATED` | 409 | 같은 시작 일시의 회차가 이미 있습니다. | M3 |
| `SCHEDULE_OUT_OF_PERIOD` | 400 | 회차 일시가 공연 기간을 벗어났습니다. | M3 |
| `SEAT_GRADE_NOT_IN_PERFORMANCE` | 400 | 이 공연의 좌석 등급이 아닙니다. | M3 |
| `SEAT_DUPLICATED` | 400 | 중복된 좌석이 있습니다. | M3 |
| `SEAT_NOT_IN_SCHEDULE` | 400 | 이 회차의 좌석이 아닌 좌석이 포함되어 있습니다. | R1 |
| `SEAT_ALREADY_RESERVED` | 409 | 이미 예매된 좌석이 포함되어 있습니다. | P7 |
| `SEAT_BUSY` | 409 | 다른 요청이 같은 좌석을 처리하고 있습니다. 잠시 후 다시 시도해 주세요. | R1 (락 대기 초과) |
| `BOOKING_NOT_OPENED` | 409 | 아직 예매가 시작되지 않았습니다. | P4 |
| `BOOKING_CLOSED` | 409 | 예매가 마감된 회차입니다. | P8 |
| `RESERVATION_SEAT_COUNT_EXCEEDED` | 400 | 한 번에 최대 4석까지 예매할 수 있습니다. | P2 |
| `RESERVATION_MEMBER_LIMIT_EXCEEDED` | 409 | 회차당 최대 4석까지 예매할 수 있습니다. | P3 |
| `RESERVATION_NOT_FOUND` | 404 | 예매 내역을 찾을 수 없습니다. | |
| `RESERVATION_ALREADY_CANCELLED` | 409 | 이미 취소된 예매입니다. | R4 |
| `CANCEL_PERIOD_EXPIRED` | 409 | 취소 가능 기간이 지났습니다. | P6 |

---

## 5. 이후 단계에서 바뀔 부분

| 시점 | 변경 | 영향받는 API |
|---|---|---|
| 시점 미정 | 리프레시 토큰 추가 (`POST /auth/refresh`, `POST /auth/logout`) | A2 응답에 `refreshToken` 추가 |
| 2개월차 | 동시성 제어 적용 | R1 내부 구현만 변경. 명세는 그대로 (같은 명세로 전후 비교) |
| 3개월차 | 대기열 도입 (`POST /queue/{scheduleId}`, 대기 순번 조회) | R1 호출 전에 대기열 토큰 필요 |
| 3개월차 | 좌석 조회 캐싱 | P3, P4 응답은 그대로, 잔여석 정합성 정책 추가 |
| 4개월차 | 결제 (`PENDING` 상태, 결제 승인 API, `Idempotency-Key` 헤더) | R1 응답 `status`가 `PENDING`으로 시작 |
| 5개월차 | 예매 완료·취소 알림을 이벤트로 분리 | 명세 변화 없음 |
