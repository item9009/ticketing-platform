# 모니터링 (Prometheus · Grafana)

2개월차 방식 비교(#44)에서 "왜 이 방식이 느린가"를 설명하려고 만든 **로컬 전용** 모니터링입니다 (#47, ADR-014). 운영 서버에는 올리지 않습니다.

```
앱(:8080 /actuator/prometheus) ◀─ 2초마다 수집 ─ Prometheus(:9090) ◀─ 조회 ─ Grafana(:3000)
```

## 실행

```powershell
# 1. DB·Redis와 함께 모니터링 컨테이너를 띄운다 (모니터링은 profile이라 따로 켠다)
docker compose --profile monitoring up -d

# 2. 앱을 호스트에서 실행한다 (로컬 프로필은 /actuator/prometheus를 연다)
.\gradlew.bat bootRun

# 3. 확인
#    Prometheus  http://localhost:9090/targets   → ticketing-app 이 UP
#    Grafana     http://localhost:3000           → 대시보드 "티켓팅 플랫폼 개요" (로그인 없이 보기만 가능)
```

- 앱이 컨테이너가 아니라 호스트에서 돌기 때문에 Prometheus는 `host.docker.internal:8080`으로 수집합니다 (`monitoring/prometheus.yml`).
- 포트는 이 PC에서만(127.0.0.1) 열립니다. Grafana 관리자 비밀번호는 `GRAFANA_PASSWORD`로 바꿀 수 있고, 없으면 개발용 값을 씁니다. 대시보드는 읽기 전용(익명 Viewer)으로 열려 있고, 파일(`monitoring/grafana/dashboards/*.json`)이 기준입니다.
- 모니터링만 끄기: `docker compose --profile monitoring stop prometheus grafana`. 수집한 데이터는 컨테이너를 지울 때(`docker compose --profile monitoring rm -f prometheus grafana`) 함께 사라집니다. 모니터링 없이 `docker compose up -d`만 하면 MySQL·Redis만 뜹니다.
- `application-prod.yml`은 `health`만 노출하므로 운영 이미지에서는 `/actuator/prometheus`가 404입니다.

## 대시보드 패널

| 구역 | 패널 | 지표 | 읽는 법 |
|---|---|---|---|
| 요청 | 초당 요청 수(상태 코드별) | `http_server_requests_seconds_count` | 201(성공)·409(경합)·5xx 비율 |
| | 응답 시간 p95 | `http_server_requests_seconds_bucket` | 예매 POST와 전체. 버킷 기반 근사값이라 k6의 p95와 조금 다를 수 있음 |
| | 에러율(5xx) | 같은 지표의 `status=~"5.."` | 409는 정상 응답이라 제외 |
| | 예매 평균 처리 시간 | `_sum / _count` | |
| DB 풀 | 커넥션 상태 | `hikaricp_connections_active / idle / pending / max` | **active가 max에 붙고 pending이 쌓이면 풀이 병목** |
| | 획득 대기·사용 시간 | `hikaricp_connections_acquire_seconds`, `_usage_seconds` | 대기가 길고 사용이 짧으면 풀이 작다는 뜻 |
| 톰캣·JVM | 톰캣 스레드 | `tomcat_threads_busy / current / config_max` | 요청이 스레드에서 막히는지 |
| | CPU | `process_cpu_usage`, `system_cpu_usage` | 같은 PC에서 k6·MySQL이 함께 돌므로 시스템 전체 값도 본다 |
| | 힙, GC 정지 | `jvm_memory_used_bytes`, `jvm_gc_pause_seconds` | |

락 대기 시간·Redis 락 지표는 이번 범위에 넣지 않았습니다. 방식 비교(#44)에서 필요해지면 추가합니다.

## 보는 방법 (부하 테스트와 함께)

k6 실행은 [load-test.md](load-test.md)를 따릅니다. 부하 구간이 짧으면 점이 몇 개 안 찍히므로 `SEATS=4000`으로 늘리고, 대시보드 시간 범위를 "최근 5분" 정도로 줄입니다. 대시보드 대신 Prometheus 쿼리(`http://localhost:9090`)로 같은 지표를 직접 조회해도 됩니다.

### 이 대시보드로 확인한 것 (#46의 spread, 동시 50명)

| 커넥션 풀 | TPS | p95 | active / pending (최대) | 시스템 CPU |
|---|---|---|---|---|
| 10 (기본) | 199~209 req/s | 325~383ms | 10 / **40** | 62~65% |
| 50 | 419 req/s | 169ms | 50 / 0 | 93% |

기본 풀(10)은 동시 50명에서 병목이고(최대 40개 요청이 커넥션을 기다림), 풀을 키우면 병목이 이 PC의 CPU로 옮겨 갑니다. 이 수치와 조건은 [load-test.md](load-test.md)에도 있습니다. 락 방식 비교는 풀 크기를 고정한 채 합니다.
