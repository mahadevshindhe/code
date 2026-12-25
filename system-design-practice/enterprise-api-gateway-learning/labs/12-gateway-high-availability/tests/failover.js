// Load for the failure tests. While it runs, kill an instance or start tests/rolling-update.sh:
//   docker compose run --rm k6
//   docker kill <name of one gateway>
import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';

const url = `${__ENV.BASE_URL || 'http://nginx:8080'}/api/v1/quotes`;
const instances = new Counter('instances');

export const options = {
  scenarios: {
    quotes: { executor: 'constant-arrival-rate', rate: 100, timeUnit: '1s', duration: __ENV.DURATION || '3m', preAllocatedVUs: 100 },
  },
  thresholds: {
    http_req_failed: ['rate<0.001'], // F1
    http_req_duration: ['p(95)<300'],
  },
};

export default function () {
  // Many clients, so that the quota of a single one does not matter.
  const response = http.get(url, { headers: { 'X-Client-Id': `load-${__VU}` } });
  check(response, { 'status is 200': (r) => r.status === 200 });
  instances.add(1, { instance: response.headers['X-Gateway-Instance'] || 'none' });
}
