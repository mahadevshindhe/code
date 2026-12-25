// 20 requests/s from one basic client (5/s, burst 10) for 30 s.
// About 10 + 5 x 30 = 160 may pass, no matter how many gateways share the load:
//   docker compose run --rm k6
//   docker compose run --rm -e BASE_URLS=http://gateway-service:8080,http://gateway-service-2:8080 k6
import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';
import { scenario } from 'k6/execution';

const gateways = (__ENV.BASE_URLS || 'http://gateway-service:8080').split(',');
const accepted = new Counter('accepted');

http.setResponseCallback(http.expectedStatuses(200, 429));

export const options = {
  scenarios: {
    quotes: { executor: 'constant-arrival-rate', rate: 20, timeUnit: '1s', duration: '30s', preAllocatedVUs: 20 },
  },
  thresholds: {
    accepted: ['count>140', 'count<180'],
    checks: ['rate==1'],
  },
};

export default function () {
  const gateway = gateways[scenario.iterationInTest % gateways.length];
  const response = http.get(`${gateway}/api/v1/quotes`, { headers: { 'X-Client-Id': 'basic-1' } });
  if (response.status === 200) {
    accepted.add(1);
  }
  check(response, {
    'a rejection says when to retry': (r) => r.status !== 429 || r.headers['Retry-After'] !== undefined,
  });
}
