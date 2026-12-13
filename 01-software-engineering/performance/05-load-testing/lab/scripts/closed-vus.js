// CLOSED model: N VU, mỗi VU gửi → chờ → gửi tiếp. So sánh với find-knee.js.
// k6 run -e BASE_URL=http://127.0.0.1:8080 -e VUS=16 scripts/closed-vus.js
import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';
const THINK = Number(__ENV.THINK_SECONDS || 0);

export const options = {
  scenarios: {
    closed: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 16),
      duration: '60s',
    },
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(90)', 'p(99)', 'max'],
};

export default function () {
  const res = http.get(`${BASE_URL}/api/quote`, { timeout: '5s' });
  check(res, { 'status 200': (r) => r.status === 200 });
  if (THINK > 0) sleep(THINK);   // think time biến closed model thành gần giống người dùng thật
}
