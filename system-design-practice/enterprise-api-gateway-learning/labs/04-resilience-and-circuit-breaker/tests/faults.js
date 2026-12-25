// F3: the recommendation service stalls after 20 s. Payments must not notice.
//   docker compose run --rm k6
import http from 'k6/http';
import { check, sleep } from 'k6';

const api = `${__ENV.BASE_URL || 'http://gateway-service:8080'}/api/v1`;
const admin = `${__ENV.WIREMOCK_URL || 'http://downstream:8080'}/__admin`;
const json = { headers: { 'Content-Type': 'application/json' } };

export const options = {
  scenarios: {
    payments: { executor: 'constant-arrival-rate', exec: 'pay', rate: 20, timeUnit: '1s', duration: '60s', preAllocatedVUs: 20 },
    recommendations: { executor: 'constant-arrival-rate', exec: 'recommend', rate: 40, timeUnit: '1s', duration: '60s', preAllocatedVUs: 60 },
    faults: { executor: 'per-vu-iterations', exec: 'injectFaults', vus: 1, iterations: 1 },
  },
  thresholds: {
    'http_req_duration{scenario:payments}': ['p(95)<200'],
    'http_req_failed{scenario:payments}': ['rate==0'],
    // Even while stalled: 300 ms per attempt, two attempts, backoff.
    'http_req_duration{scenario:recommendations}': ['max<1500'],
    checks: ['rate==1'],
  },
};

export function pay() {
  check(http.post(`${api}/payments`, '{"amount":"42.50"}', json), { 'payment accepted': (r) => r.status === 201 });
}

export function recommend() {
  check(http.get(`${api}/recommendations`), { 'normal or degraded, never an error': (r) => r.status === 200 });
}

export function injectFaults() {
  sleep(20);
  http.put(`${admin}/scenarios/recommendations/state`, '{"state":"slow"}', json);
  sleep(20);
  http.put(`${admin}/scenarios/recommendations/state`, '{"state":"Started"}', json);
}

export function teardown() {
  http.post(`${admin}/scenarios/reset`);
}
