// Tìm điểm gãy bằng OPEN model: tăng dần arrival rate theo bậc, mỗi bậc giữ đủ lâu để ổn định.
// Chạy: k6 run -e BASE_URL=http://127.0.0.1:8080 scripts/find-knee.js
// Docker (Windows/macOS): docker run --rm -i -e BASE_URL=http://host.docker.internal:8080 grafana/k6 run - < scripts/find-knee.js
import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';

// Bậc: 50 → 260 req/s. Ramp 10s lên mỗi bậc, giữ 30s.
const levels = [50, 100, 150, 175, 190, 200, 220, 260];
const stages = [];
for (const r of levels) {
  stages.push({ target: r, duration: '10s' });
  stages.push({ target: r, duration: '30s' });
}

export const options = {
  scenarios: {
    knee: {
      executor: 'ramping-arrival-rate',   // open model: k6 đo từ thời điểm lẽ ra phải gửi
      startRate: 10,
      timeUnit: '1s',
      preAllocatedVUs: 50,
      maxVUs: 2000,                        // đủ lớn để k6 không tự biến thành closed model
      stages,
    },
  },
  // Ngưỡng = tiêu chí pass/fail. k6 trả exit code ≠ 0 nếu vi phạm (dùng trong CI).
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(99)<200'],
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(90)', 'p(99)', 'max'],
};

export default function () {
  const res = http.get(`${BASE_URL}/api/quote`, { timeout: '5s' });
  check(res, { 'status 200': (r) => r.status === 200 });
}
