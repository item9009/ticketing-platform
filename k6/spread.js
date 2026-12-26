// 여러 좌석에 분산된 시나리오 (#46).
// 요청마다 서로 다른 좌석을 예매하므로 좌석 경합은 없다. 락 방식이 평소 처리량(TPS, p95)에 주는 비용을 본다.
// 회원 한 명이 한 회차에서 4석까지만 예매할 수 있어서(P3), 좌석 4개마다 회원 1명을 쓴다.
//
// 실행: docs/load-test.md
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { countReservedSeats, createMembers, createSchedule, newRunId, report, reserve, metricValue, reserveMetricThresholds } from './lib.js';

const VUS = Number(__ENV.VUS || 50);
const SEATS = Number(__ENV.SEATS || 1000); // 4의 배수. 요청 수 = 좌석 수

const reservedSeats = new Counter('reserved_seats_in_db');

export const options = {
  scenarios: {
    spread: { executor: 'shared-iterations', vus: VUS, iterations: SEATS, maxDuration: '10m' },
  },
  setupTimeout: '15m',
  thresholds: {
    ...reserveMetricThresholds,
    // 좌석이 겹치지 않으므로 전부 성공해야 한다
    reserve_ok: [`count==${SEATS}`],
  },
};

export function setup() {
  if (SEATS % 4 !== 0) throw new Error('SEATS는 4의 배수여야 합니다 (회원당 4석 한도).');
  const runId = newRunId();
  const { scheduleId, seatIds } = createSchedule(runId, SEATS);
  const tokens = createMembers(runId, SEATS / 4);
  return { scheduleId, seatIds, tokens };
}

export default function (data) {
  // shared-iterations에서는 VU마다 __ITER가 겹치므로, 시나리오 전체에서 유일한 반복 번호를 쓴다.
  const n = exec.scenario.iterationInTest;
  reserve(data.tokens[Math.floor(n / 4)], data.scheduleId, [data.seatIds[n]]);
}

export function teardown(data) {
  reservedSeats.add(countReservedSeats(data.scheduleId));
}

export function handleSummary(data) {
  const ok = metricValue(data, 'reserve_ok', 'count');
  const reserved = metricValue(data, 'reserved_seats_in_db', 'count');
  return {
    stdout: report(`좌석 ${SEATS}개에 분산 (동시 ${VUS}명)`, data, [
      `예매 성공 ${ok}건, DB의 RESERVED 좌석 ${reserved}개 (기대: 둘 다 ${SEATS})`,
    ]),
  };
}
