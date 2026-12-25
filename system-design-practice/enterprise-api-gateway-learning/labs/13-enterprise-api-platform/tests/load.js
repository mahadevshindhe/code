// F5. The quotas are per user and the lab has two customers, so the rate stays below 2 x 10 reads/s
// and 2 x 2 payments/s. For exercise 6 create more users or raise lab.quotas.
//   docker compose run --rm k6
//   docker compose run --rm -e DURATION=1m k6
import http from 'k6/http';
import { check } from 'k6';

const api = `${__ENV.BASE_URL || 'http://gateway-service:8080'}/api/v2`;
const tokenUrl = `${__ENV.KEYCLOAK_URL || 'http://keycloak:8080'}/realms/gateway-lab/protocol/openid-connect/token`;
const duration = __ENV.DURATION || '10m';
const customers = [{ name: 'alice', order: '1001', amount: '42.50' }, { name: 'bob', order: '1002', amount: '10.00' }];

export const options = {
  scenarios: {
    reads: { executor: 'constant-arrival-rate', exec: 'read', rate: 16, timeUnit: '1s', duration, preAllocatedVUs: 10 },
    payments: { executor: 'constant-arrival-rate', exec: 'pay', rate: 2, timeUnit: '1s', duration, preAllocatedVUs: 4 },
  },
  thresholds: {
    'http_req_duration{kind:api}': ['p(95)<300'],
    'http_req_failed{kind:api}': ['rate<0.0005'],
  },
};

let token;
let renewAt = 0;

function customer() {
  const user = customers[__VU % customers.length];
  if (Date.now() > renewAt) { // tokens live for 5 minutes
    const response = http.post(tokenUrl, {
      grant_type: 'password', client_id: 'meridian-cli', username: user.name, password: `${user.name}-lab-only`,
    });
    token = response.json('access_token');
    renewAt = Date.now() + 240000;
  }
  return user;
}

function params(headers) {
  return { headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json', ...headers }, tags: { kind: 'api' } };
}

export function read() {
  const user = customer();
  check(http.get(`${api}/orders/${user.order}`, params()), { 'order read': (r) => r.status === 200 });
}

export function pay() {
  const user = customer();
  const body = JSON.stringify({ orderId: user.order, amount: { value: user.amount, currency: 'GBP' } });
  const response = http.post(`${api}/payments`, body, params({ 'Idempotency-Key': crypto.randomUUID() }));
  check(response, { 'payment captured': (r) => r.status === 201 });
}
