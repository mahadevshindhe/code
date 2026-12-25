// Constant traffic for a rollout: 50 requests/s, so a 5% canary gets about 300 in two minutes.
//   docker compose run --rm k6                    (stop with Ctrl+C)
//   docker compose run --rm -e DURATION=60s k6
import http from 'k6/http';
import { Counter } from 'k6/metrics';

const url = `${__ENV.BASE_URL || 'http://gateway-service:8080'}/api/v1/prices/sku-1`;
const served = new Counter('served');

export const options = {
  scenarios: {
    prices: { executor: 'constant-arrival-rate', rate: 50, timeUnit: '1s', duration: __ENV.DURATION || '15m', preAllocatedVUs: 50 },
  },
  thresholds: {
    http_req_failed: ['rate==0'], // P3; expected to fail while an error fault is active
    // Thresholds make k6 print both versions separately.
    'served{version:pricing-stable}': ['count>=0'],
    'served{version:pricing-canary}': ['count>=0'],
  },
};

export default function () {
  const response = http.get(url);
  served.add(1, { version: response.headers['X-Served-By'] || 'none' });
}
