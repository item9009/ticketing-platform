// k6 공통 코드: 데이터 준비(setup)와 결과 분류. 시나리오는 hot-seat.js, spread.js.
import http from 'k6/http';
import { check, fail } from 'k6';
import { Counter, Trend } from 'k6/metrics';

export const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const API = `${BASE_URL}/api/v1`;
const JSON_HEADERS = { 'Content-Type': 'application/json' };
// 부하 테스트용 계정의 비밀번호. 운영 계정에 쓰지 않는 값이다.
const MEMBER_PASSWORD = __ENV.MEMBER_PASSWORD || 'LoadTest-dev1!';

// 예매 요청의 이름 태그. 준비 단계(가입·로그인 등)의 요청과 섞이지 않게 이 태그가 붙은 요청만 집계한다.
export const RESERVE_TAG = 'POST /reservations';
// 예상한 응답(201 예매 성공, 409 좌석 경합)만 정상으로 본다. 그 외(5xx, 401, 400 등)는 실패로 센다.
const RESERVE_EXPECTED = http.expectedStatuses(201, 409);

/** 예매 요청 기준 지표의 임계값. 값은 느슨하게 두고, 요약에 이 지표들이 나오게 하는 것이 목적이다. */
export const reserveMetricThresholds = {
  [`http_reqs{name:${RESERVE_TAG}}`]: ['count>=0'],
  [`http_req_duration{name:${RESERVE_TAG}}`]: ['p(95)<60000'],
  // 5xx 같은 예상 밖 응답이 1% 미만이어야 한다 (409 경합은 정상 응답이라 포함하지 않는다)
  [`http_req_failed{name:${RESERVE_TAG}}`]: ['rate<0.01'],
};

// 예매 응답의 결과별 건수. 방식 비교(#44)에서 "어떻게 실패했는가"를 보는 값이다.
export const outcomes = {
  ok: new Counter('reserve_ok'), // 201
  alreadyReserved: new Counter('reserve_seat_already_reserved'), // 409 SEAT_ALREADY_RESERVED
  busy: new Counter('reserve_seat_busy'), // 409 SEAT_BUSY (락 대기 초과, 교착)
  memberLimit: new Counter('reserve_member_limit'), // 409 RESERVATION_MEMBER_LIMIT_EXCEEDED (시나리오 설계 오류 신호)
  other: new Counter('reserve_other'), // 그 외
};

// 예매 요청을 보낸 시각(epoch ms). 첫 요청~마지막 요청 구간으로 TPS를 구한다.
// k6의 http_reqs rate는 setup()(회원 가입·BCrypt) 시간까지 나눈 값이라 부하 구간의 TPS보다 훨씬 낮게 나온다.
const sentAt = new Trend('reserve_sent_at_ms');

export function recordOutcome(res) {
  if (res.status === 201) {
    outcomes.ok.add(1);
    return;
  }
  const code = res.status === 409 ? res.json('code') : null;
  if (code === 'SEAT_ALREADY_RESERVED') outcomes.alreadyReserved.add(1);
  else if (code === 'SEAT_BUSY') outcomes.busy.add(1);
  else if (code === 'RESERVATION_MEMBER_LIMIT_EXCEEDED') outcomes.memberLimit.add(1);
  else outcomes.other.add(1);
}

export function reserve(token, scheduleId, seatIds) {
  sentAt.add(Date.now());
  const res = http.post(`${API}/reservations`, JSON.stringify({ scheduleId, scheduleSeatIds: seatIds }), {
    headers: { ...JSON_HEADERS, Authorization: `Bearer ${token}` },
    tags: { name: RESERVE_TAG },
    responseCallback: RESERVE_EXPECTED,
  });
  recordOutcome(res);
  return res;
}

function post(path, body, token) {
  const headers = token ? { ...JSON_HEADERS, Authorization: `Bearer ${token}` } : JSON_HEADERS;
  return http.post(`${API}${path}`, JSON.stringify(body), { headers });
}

function pad(n) {
  return String(n).padStart(2, '0');
}

function dateOf(daysFromToday) {
  const d = new Date(Date.now() + daysFromToday * 86400000);
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`;
}

/**
 * 공연·회차·좌석을 만들고 열린 상태로 바꾼다. 좌석은 A구역 1열 1번부터 seatCount개.
 * 서버(Asia/Seoul)와 k6(UTC) 시간대가 달라도 예매가 열려 있도록 날짜에 여유를 둔다:
 * 예매 오픈은 어제, 회차는 일주일 뒤 19시.
 */
export function createSchedule(runId, seatCount) {
  const email = __ENV.ADMIN_EMAIL;
  const password = __ENV.ADMIN_PASSWORD;
  if (!email || !password) {
    fail('ADMIN_EMAIL, ADMIN_PASSWORD 환경 변수가 필요합니다. 서버를 띄울 때 쓴 관리자 계정을 넣어 주세요.');
  }
  const login = post('/auth/login', { email, password });
  check(login, { '관리자 로그인': (r) => r.status === 200 }) || fail(`관리자 로그인 실패: ${login.status} ${login.body}`);
  const admin = login.json('accessToken');

  const performance = post('/admin/performances', {
    title: `k6-${runId}`,
    venueName: '부하 테스트 홀',
    startDate: dateOf(0),
    endDate: dateOf(30),
    runningMinutes: 120,
    bookingOpenAt: `${dateOf(-1)}T00:00:00`,
    seatGrades: [{ name: 'R', price: 132000 }],
  }, admin);
  performance.status === 201 || fail(`공연 등록 실패: ${performance.status} ${performance.body}`);
  const performanceId = performance.json('performanceId');

  const open = http.patch(`${API}/admin/performances/${performanceId}/status`, JSON.stringify({ status: 'OPEN' }), {
    headers: { ...JSON_HEADERS, Authorization: `Bearer ${admin}` },
  });
  open.status === 200 || fail(`공연 오픈 실패: ${open.status} ${open.body}`);

  const schedule = post(`/admin/performances/${performanceId}/schedules`, {
    startAt: `${dateOf(7)}T19:00:00`,
    seatLayout: [{ section: 'A', seatRow: '1', seatNumberFrom: 1, seatNumberTo: seatCount, gradeName: 'R' }],
  }, admin);
  schedule.status === 201 || fail(`회차 등록 실패: ${schedule.status} ${schedule.body}`);
  const scheduleId = schedule.json('scheduleId');

  const seats = http.get(`${API}/schedules/${scheduleId}/seats`).json('seats');
  return { scheduleId, seatIds: seats.map((s) => s.scheduleSeatId) };
}

/** 회원 count명을 가입·로그인시켜 토큰 배열을 돌려준다. 시나리오 시간에는 포함되지 않는 준비 단계다. */
export function createMembers(runId, count) {
  const tokens = [];
  const chunk = 10; // BCrypt가 느려서 한 번에 조금씩 병렬로 보낸다
  for (let from = 0; from < count; from += chunk) {
    const indexes = [];
    for (let i = from; i < Math.min(from + chunk, count); i++) indexes.push(i);
    const emailOf = (i) => `k6-${runId}-${i}@example.com`;
    const signups = http.batch(indexes.map((i) => ['POST', `${API}/members`,
      JSON.stringify({ email: emailOf(i), password: MEMBER_PASSWORD, name: `k6-${i}` }), { headers: JSON_HEADERS }]));
    signups.forEach((r) => r.status === 201 || fail(`회원가입 실패: ${r.status} ${r.body}`));
    const logins = http.batch(indexes.map((i) => ['POST', `${API}/auth/login`,
      JSON.stringify({ email: emailOf(i), password: MEMBER_PASSWORD }), { headers: JSON_HEADERS }]));
    logins.forEach((r) => {
      r.status === 200 || fail(`로그인 실패: ${r.status} ${r.body}`);
      tokens.push(r.json('accessToken'));
    });
  }
  return tokens;
}

/** 좌석 상태를 API로 읽어 RESERVED 개수를 센다. 성공 응답 수와 비교하면 중복 예매 건수를 알 수 있다. */
export function countReservedSeats(scheduleId) {
  const seats = http.get(`${API}/schedules/${scheduleId}/seats`).json('seats');
  return seats.filter((s) => s.status === 'RESERVED').length;
}

export function newRunId() {
  return Date.now().toString(36);
}

// handleSummary용 도우미
export function metricValue(data, name, key) {
  const metric = data.metrics[name];
  return metric && metric.values && metric.values[key] !== undefined ? metric.values[key] : 0;
}

/** 부하가 걸린 구간(초). 첫 요청 시각부터 마지막 요청 시각까지. */
function loadSeconds(data) {
  return (metricValue(data, 'reserve_sent_at_ms', 'max') - metricValue(data, 'reserve_sent_at_ms', 'min')) / 1000;
}

function tps(data) {
  const seconds = loadSeconds(data);
  return seconds > 0 ? metricValue(data, tagged('http_reqs'), 'count') / seconds : 0;
}

const tagged = (name) => `${name}{name:${RESERVE_TAG}}`;

/** 시나리오 결과를 한 블록으로 요약한다. README 11장 표에 옮길 값이다. */
export function report(title, data, extra) {
  const count = (name) => metricValue(data, name, 'count');
  const ok = count('reserve_ok');
  const lines = [
    `===== ${title} =====`,
    `예매 요청 수: ${count(tagged('http_reqs'))} (예매 성공 ${ok}, 이미 예약됨 ${count('reserve_seat_already_reserved')}, ` +
      `SEAT_BUSY ${count('reserve_seat_busy')}, 인원 한도 ${count('reserve_member_limit')}, 기타 ${count('reserve_other')})`,
    `TPS: ${tps(data).toFixed(1)} req/s (첫 예매 요청~마지막 예매 요청 구간 ${(loadSeconds(data)).toFixed(1)}초)`,
    `응답 시간(ms): 평균 ${metricValue(data, tagged('http_req_duration'), 'avg').toFixed(1)} · ` +
      `p95 ${metricValue(data, tagged('http_req_duration'), 'p(95)').toFixed(1)} · 최대 ${metricValue(data, tagged('http_req_duration'), 'max').toFixed(1)}`,
    `예상 밖 실패율(5xx 등): ${(metricValue(data, tagged('http_req_failed'), 'rate') * 100).toFixed(2)}%`,
    ...extra,
    '',
  ];
  return lines.join('\n');
}
