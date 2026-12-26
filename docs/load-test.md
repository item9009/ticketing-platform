# 부하 테스트 (k6)

2개월차 락 방식 비교(#44)에 쓰는 부하 시나리오입니다. JUnit 동시성 테스트(`ReservationConcurrencyTestBase`)는 **정합성**(중복 0)을 라운드로 확인하고, k6는 **처리량과 응답 시간**(TPS, p95)을 HTTP로 잽니다.

## 시나리오

| 파일 | 상황 | 보는 것 |
|---|---|---|
| `k6/hot-seat.js` | 회원 `VUS`(기본 50)명이 같은 순간에 같은 좌석 하나를 예매하고, 1초(`SLOT_MS`) 뒤 다음 좌석으로 넘어간다. `ROUNDS`(기본 20)개 좌석 | 경합 때의 p95, 실패 사유(`SEAT_ALREADY_RESERVED`·`SEAT_BUSY`), 중복 예매 |
| `k6/spread.js` | `SEATS`(기본 1,000)개 좌석을 서로 다른 좌석으로 `VUS`명이 나눠 예매. 경합 없음 | 평소 처리량(TPS)과 p95. 락 방식이 비용만 얼마나 더하는지 |

- 좌석 하나에 성공은 정확히 1건이어야 합니다. `hot-seat`의 기대값은 "성공 = RESERVED 좌석 = `ROUNDS`".
- `hot-seat`의 TPS는 `SLOT_MS`가 정하는 속도(좌석당 1초)에 묶여 있어 처리량 지표로 쓰지 않습니다. 이 시나리오의 지표는 p95와 실패 사유입니다. 처리량은 `spread`로 봅니다.
- 회원은 한 회차에서 4석까지만 예매할 수 있어서(P3) `spread`는 좌석 4개마다 회원 1명을 씁니다. 그래서 `RESERVATION_MEMBER_LIMIT_EXCEEDED`가 나오면 시나리오 설계 오류입니다 (요약의 "인원 한도").

## 흐름과 토큰

각 스크립트의 `setup()`(측정 시간에 포함되지 않음)이 아래를 합니다.

1. 관리자 로그인 (`ADMIN_EMAIL`, `ADMIN_PASSWORD` 환경 변수. 서버를 띄울 때 쓴 계정)
2. 공연 등록 → `OPEN` → 회차·좌석 등록 (제목 `k6-<실행 id>`, 예매는 이미 열려 있고 회차는 일주일 뒤)
3. 회원 가입·로그인을 병렬로 반복해 **토큰을 미리 발급**해 둡니다. BCrypt(가입·로그인)가 느려서 예매 측정에 섞이지 않게 하려는 것이고, VU는 자기 번호(`__VU`)의 토큰만 씁니다. 토큰 유효 시간은 1시간이라 시나리오 중에 만료되지 않습니다.

실행할 때마다 새 공연·회원을 만들기 때문에 같은 DB에 여러 번 돌려도 서로 영향이 없습니다. 쌓인 데이터는 `docker compose down -v`로 지웁니다.

## 실행 방법 (Windows, k6는 Docker로)

k6를 설치하지 않고 `grafana/k6` 이미지를 씁니다. 서버는 호스트에서 `bootRun`으로 띄우고, k6 컨테이너는 `host.docker.internal`로 접근합니다.

```powershell
# 1. DB
docker compose up -d

# 2. 서버: 관리자 계정과 락 방식을 지정하고, SQL 로그는 끈다 (측정을 방해한다)
$env:ADMIN_EMAIL='admin@example.com'; $env:ADMIN_PASSWORD='<관리자 비밀번호>'
$env:RESERVATION_LOCK_STRATEGY='pessimistic'     # none | pessimistic
$env:LOGGING_LEVEL_ORG_HIBERNATE_SQL='info'
.\gradlew.bat bootRun

# 3. k6 (다른 터미널)
docker run --rm -v "${PWD}/k6:/scripts" `
  -e BASE_URL=http://host.docker.internal:8080 `
  -e ADMIN_EMAIL=admin@example.com -e ADMIN_PASSWORD='<관리자 비밀번호>' `
  grafana/k6 run --quiet /scripts/hot-seat.js          # 또는 spread.js
```

옵션 환경 변수: `VUS`(동시 사용자), `ROUNDS`·`SLOT_MS`(hot-seat), `SEATS`(spread, 4의 배수), `BASE_URL`, `MEMBER_PASSWORD`. 값은 `-e NAME=값`으로 넘깁니다. k6가 로컬에 설치돼 있다면 `k6 run -e ... k6/hot-seat.js`로 같습니다.

## 방식 비교 자동 실행 (`k6/compare.ps1`, #44)

방식(기본 `none`·`pessimistic`)마다 서버를 `java -jar`로 새로 띄우고, 워밍업(결과 버림) 뒤 hot-seat·spread를 각 3회 돌려 중앙값을 낸다. 실행 사이에는 `k6/cleanup.sql`로 k6가 만든 데이터를 지워 뒤에 도는 방식이 불리해지지 않게 한다. 결과 원본은 `k6/results/<시각>/`(git 제외)에 남는다. 전체는 30분 안팎 걸리고, 그동안 PC를 다른 일에 쓰면 값이 흔들린다.

```powershell
docker compose --profile monitoring up -d   # MySQL (Prometheus·Grafana까지 켜 두면 풀 지표도 요약에 들어간다)
$env:ADMIN_EMAIL='admin@example.com'; $env:ADMIN_PASSWORD='<관리자 비밀번호>'
.\k6\compare.ps1                            # 옵션: -Strategies pessimistic -Runs 1 -PoolSize 10 -Vus 50
```

결과 표와 해석은 README 11장 "락 방식 비교 (#44)".

> **낙관적 락·Redis 분산락은 #44에서 지웠다** (ADR-015). 네 방식을 다시 비교하려면 태그 `lock-comparison`을 체크아웃해서(`git switch --detach lock-comparison`) `-Strategies none,pessimistic,optimistic,redis`로 실행한다. 그 시점에는 `docker compose up -d`로 Redis도 함께 띄워야 한다.

## 수집하는 값

요약 맨 끝에 한 블록으로 나옵니다. 준비 단계의 요청(로그인 등)은 빼고 **예매 요청만** 집계합니다.

| 값 | 어떻게 구하나 |
|---|---|
| TPS | 예매 요청 수 ÷ (첫 예매 요청 ~ 마지막 예매 요청 시각). k6의 `http_reqs` rate는 `setup()`(회원 가입·BCrypt, 수십 초) 시간까지 나눠서 실제보다 훨씬 낮게 나오므로 쓰지 않는다 |
| p95 | 예매 요청의 `http_req_duration` p(95) |
| 실패율 | 5xx·401·400 같은 예상 밖 응답의 비율 (`http_req_failed`). 201(성공)과 409(좌석 경합)는 정상 응답으로 센다. 1% 이상이면 k6가 실패로 끝난다 |
| 실패 사유 | 409의 `code`로 나눈 건수: `SEAT_ALREADY_RESERVED`, `SEAT_BUSY`(락 대기 초과·교착), 인원 한도, 기타 |
| 중복 예매 | 시나리오가 끝나면 좌석 배치도 API(P4)로 RESERVED 좌석 수를 읽는다. **성공 응답 수 − RESERVED 좌석 수**가 초과 성공(중복) 건수다 |

중복 건수는 DB로도 확인할 수 있습니다 (`k6/duplicates.sql`). 락 없는 `none`으로 돌린 첫 실행에서 k6 요약의 초과 성공 19건과 이 쿼리의 추가 예매 합계 19건(중복 좌석 16개)이 같았습니다.

```powershell
docker exec -i ticketing-mysql mysql -uticketing -pticketing ticketing < k6/duplicates.sql
```

## 측정할 때 맞춰야 하는 조건

- 서버·MySQL·k6가 같은 PC에서 돕니다. 절대 수치보다 **같은 조건에서 방식을 바꿔 비교**하는 용도입니다. 방식 사이에는 서버만 다시 띄우고, 사용자 수·좌석 수·SQL 로그 설정은 그대로 둡니다.
- Hibernate SQL 로그(`org.hibernate.SQL: debug`)가 기본으로 켜져 있어서 끄고 잽니다. spread(1,000좌석)에서 껐을 때 p95가 358ms에서 298ms로 줄었습니다. TPS 비교는 아래 "TPS 집계 오류" 때문에 쓰지 못합니다.
- 앞 구간(`setup()`)의 BCrypt가 CPU를 쓰므로, 좌석이 많을수록 준비 시간이 깁니다 (4,000좌석이면 회원 1,000명, 약 40초). 부하 구간은 10~20초 정도로 짧아서, 모니터링(Prometheus 수집 간격 2초)으로 볼 때는 `SEATS=4000`처럼 늘려서 잽니다. 모니터링은 [monitoring.md](monitoring.md).
- DB 커넥션 풀은 Hikari 기본(10개)입니다. 방식을 비교하는 동안 바꾸지 않습니다. 바꾸면 함께 기록합니다.

## 첫 실행 결과 (스크립트 확인용, 방식 비교는 #44)

로컬 PC 한 대(서버·MySQL·k6 공용), SQL 로그 끔, 동시 50명.

| 시나리오 | 락 방식 | 커넥션 풀 | 결과 |
|---|---|---|---|
| hot-seat 50명 × 20좌석 | none | 10 | 성공 39건·RESERVED 20개 → **중복 19건**, `SEAT_BUSY`(교착) 190건 |
| hot-seat 50명 × 20좌석 | pessimistic | 10 | 성공 20·RESERVED 20 → 중복 0, 이미 예약됨 980, p95 224ms (SQL 로그 켠 상태) |
| spread 4,000좌석 | pessimistic | 10 (기본) | **199~209 req/s**, p95 325~383ms (2회), 실패 0 |
| spread 4,000좌석 | pessimistic | 50 | **419 req/s**, p95 169ms, 실패 0 |

모니터링(#47)으로 본 원인: 풀 10에서는 `hikaricp_connections_active`가 10(최대)에 붙고 `pending`이 40까지 쌓였다(동시 50명 중 40명이 커넥션을 기다림). 풀 50에서는 `pending` 0이고 대신 시스템 전체 CPU가 93%라서 이 PC 자체가 한계에 가깝다. 풀 10에서는 CPU가 62~65%라 여유가 있었다. 즉 기본 풀이 이 부하에서 병목이고, 풀을 키우면 이 PC의 CPU로 병목이 옮겨 간다. 방식 비교(#44)는 풀 크기를 고정하고 비교한다.

### TPS 집계 오류 (수정함, #47)

#46에서 처음 만든 스크립트는 k6의 `http_reqs` rate를 TPS로 보고했다. 이 값은 `setup()` 시간까지 포함한 전체 실행 시간으로 나눈 값이라, 실제 부하 구간의 TPS(약 440~485 req/s, 풀 50·1,000좌석)보다 훨씬 낮은 53~66 req/s로 나왔다. 그래서 당시 "50 VU로 약 54 req/s에 머문다"고 적은 것은 **잘못된 해석**이었다. Prometheus로 서버가 받은 요청 시계열을 보고 알았다(예매 요청이 마지막 10초에 몰려 있었고 서버는 초당 400건 이상을 처리했다). 지금은 첫 예매 요청과 마지막 예매 요청 사이 시간으로 계산한다.
