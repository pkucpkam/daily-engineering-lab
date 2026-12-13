// SOAK: 70% năng lực trong thời gian dài để lộ rò rỉ (memory, connection, file descriptor), GC old gen, log đầy đĩa.
// Mặc định 2 giờ: k6 run -e BASE_URL=http://127.0.0.1:8080 -e DURATION=2h scripts/soak.js
import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';

export const options = {
  scenarios: {
    soak: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.RATE || 140),      // ~70% của điểm gãy ~200 req/s
      timeUnit: '1s',
      duration: __ENV.DURATION || '2h',
      preAllocatedVUs: 50,
      maxVUs: 1000,
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.001'],
    http_req_duration: ['p(99)<100'],
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(90)', 'p(99)', 'max'],
};

export default function () {
  const res = http.get(`${BASE_URL}/api/quote`, { timeout: '5s' });
  check(res, { 'status 200': (r) => r.status === 200 });
}
