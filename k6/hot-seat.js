// 같은 좌석에 몰리는 시나리오 (#46).
// 회원 VUS명이 같은 순간에 같은 좌석 하나를 예매하고, 그 좌석이 팔리면 다음 좌석으로 넘어간다 (오픈 직후 인기 좌석).
// 좌석 하나당 성공은 정확히 1건이어야 한다. 성공 응답 수가 RESERVED 좌석 수보다 많으면 그 차이가 중복 예매다.
//
// 실행: docs/load-test.md
import { sleep } from 'k6';
import { Counter } from 'k6/metrics';
import { countReservedSeats, createMembers, createSchedule, newRunId, report, reserve, metricValue, reserveMetricThresholds } from './lib.js';

const VUS = Number(__ENV.VUS || 50);
const ROUNDS = Number(__ENV.ROUNDS || 20); // 경합할 좌석 수
const SLOT_MS = Number(__ENV.SLOT_MS || 1000); // 좌석 하나에 모두가 한 번씩 요청하는 간격

const reservedSeats = new Counter('reserved_seats_in_db');

export const options = {
  scenarios: {
    hot: { executor: 'per-vu-iterations', vus: VUS, iterations: ROUNDS, maxDuration: '10m' },
  },
  setupTimeout: '10m',
  thresholds: reserveMetricThresholds,
};

export function setup() {
  const runId = newRunId();
  const { scheduleId, seatIds } = createSchedule(runId, ROUNDS);
  const tokens = createMembers(runId, VUS);
  // 준비가 끝난 뒤 5초 있다가 첫 좌석 시간이 시작되게 해 모든 VU가 같은 순간에 출발한다.
  return { scheduleId, seatIds, tokens, startAt: Date.now() + 5000 };
}

export default function (data) {
  const round = __ITER; // 모든 VU가 같은 순서로 같은 좌석을 노린다
  const slotStart = data.startAt + round * SLOT_MS;
  const wait = slotStart - Date.now();
  if (wait > 0) sleep(wait / 1000);
  reserve(data.tokens[__VU - 1], data.scheduleId, [data.seatIds[round]]);
  // 응답이 늦어도 다음 좌석 시간 전에는 출발하지 않는다. 늦으면 바로 다음 좌석으로 간다.
}

export function teardown(data) {
  reservedSeats.add(countReservedSeats(data.scheduleId));
}

export function handleSummary(data) {
  const ok = metricValue(data, 'reserve_ok', 'count');
  const reserved = metricValue(data, 'reserved_seats_in_db', 'count');
  return {
    stdout: report(`같은 좌석에 동시 ${VUS}명 x ${ROUNDS}좌석`, data, [
      `예매 성공 ${ok}건, DB의 RESERVED 좌석 ${reserved}개 → 중복 예매(초과 성공) ${Math.max(0, ok - reserved)}건 (기대: 성공 = 좌석 = ${ROUNDS})`,
    ]),
  };
}
