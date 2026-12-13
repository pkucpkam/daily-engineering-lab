// SPIKE: tải nền 80 req/s, nhảy lên 400 req/s trong 20s, rồi về nền. Quan sát thời gian HỒI PHỤC.
// k6 run -e BASE_URL=http://127.0.0.1:8080 scripts/spike.js
import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';

export const options = {
  scenarios: {
    spike: {
      executor: 'ramping-arrival-rate',
      startRate: 80,
      timeUnit: '1s',
      preAllocatedVUs: 100,
      maxVUs: 3000,
      stages: [
        { target: 80, duration: '60s' },
        { target: 400, duration: '5s' },
        { target: 400, duration: '20s' },
        { target: 80, duration: '5s' },
        { target: 80, duration: '120s' },   // hệ có về lại p99 ban đầu không? sau bao lâu?
      ],
    },
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(90)', 'p(99)', 'max'],
};

export default function () {
  const res = http.get(`${BASE_URL}/api/quote`, { timeout: '5s' });
  check(res, { 'status 200': (r) => r.status === 200 });
}
