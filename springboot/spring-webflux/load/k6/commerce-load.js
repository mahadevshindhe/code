// Load test: storefront browsing plus order placement, against a running stack.
//
//   docker compose --profile app up -d
//   docker run --rm -i --network reactive-commerce_default \
//     -e BASE_URL=http://app:8080 -e ADMIN_USER=... -e ADMIN_PASSWORD=... \
//     grafana/k6 run - < load/k6/commerce-load.js
//
// Never point it at production: it creates products, customers and orders.
// Rates per second: BROWSE_RATE (default 100) and ORDER_RATE (default 10); DURATION (default 60s).
// Run it twice and read the second result: the first run on a fresh JVM also measures JIT warm-up.
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const CUSTOMERS = 20;
const JSON_HEADERS = { 'Content-Type': 'application/json' };
const ordersAccepted = new Counter('orders_accepted');

export const options = {
  scenarios: {
    browse: {          // many readers: catalogue list and product detail (Redis cache-aside)
      executor: 'constant-arrival-rate', rate: Number(__ENV.BROWSE_RATE || 100), timeUnit: '1s', duration: __ENV.DURATION || '60s',
      preAllocatedVUs: 20, maxVUs: 100, exec: 'browse',
    },
    order: {           // fewer writers: each order starts a saga over Kafka
      executor: 'constant-arrival-rate', rate: Number(__ENV.ORDER_RATE || 10), timeUnit: '1s', duration: __ENV.DURATION || '60s',
      preAllocatedVUs: 10, maxVUs: 50, exec: 'order',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{scenario:browse}': ['p(95)<300'],
    'http_req_duration{scenario:order}': ['p(95)<800'],
  },
};

export function setup() {
  const admin = http.post(`${BASE}/api/v1/auth/token`,
    JSON.stringify({ username: __ENV.ADMIN_USER, password: __ENV.ADMIN_PASSWORD }), { headers: JSON_HEADERS });
  check(admin, { 'admin login': (r) => r.status === 200 }) || fail(`admin login failed: ${admin.status}`);
  const auth = { headers: { ...JSON_HEADERS, Authorization: `Bearer ${admin.json('accessToken')}` } };

  const products = [];
  for (let i = 0; i < 5; i++) {
    const p = http.post(`${BASE}/api/v1/products`, JSON.stringify({
      sku: `K6-${Date.now()}-${i}`, name: `Load lamp ${i}`, category: 'load',
      price: { amount: `${10 + i}.00`, currency: 'EUR' },
    }), auth);
    http.post(`${BASE}/api/v1/inventory/${p.json('id')}/restock`, JSON.stringify({ quantity: 1000000 }), auth);
    products.push(p.json('id'));
  }

  // Signup returns a token directly, so the run never touches the login rate limiter
  const tokens = [];
  for (let i = 0; i < CUSTOMERS; i++) {
    const s = http.post(`${BASE}/api/v1/auth/signup`, JSON.stringify({
      email: `k6-${Date.now()}-${i}@example.com`, fullName: `Load Shopper ${i}`, password: 'a long enough password',
    }), { headers: JSON_HEADERS });
    const token = s.status === 201 ? s.json('token.accessToken') : null;
    if (!token) fail(`signup ${i} failed: ${s.status} ${s.body}`); // else every order would silently be a 401
    tokens.push(token);
  }
  return { products, tokens };
}

export function browse(data) {
  const list = http.get(`${BASE}/api/v1/products?limit=20`, { tags: { name: 'GET /products' } });
  check(list, { 'list 200': (r) => r.status === 200 });
  const id = data.products[Math.floor(Math.random() * data.products.length)];
  const one = http.get(`${BASE}/api/v1/products/${id}`, { tags: { name: 'GET /products/{id}' } });
  check(one, { 'detail 200': (r) => r.status === 200 });
}

export function order(data) {
  const token = data.tokens[Math.floor(Math.random() * data.tokens.length)];
  const id = data.products[Math.floor(Math.random() * data.products.length)];
  const res = http.post(`${BASE}/api/v1/orders`, JSON.stringify({ lines: [{ productId: id, quantity: 1 }] }), {
    headers: { ...JSON_HEADERS, Authorization: `Bearer ${token}`, 'Idempotency-Key': `k6-${__VU}-${__ITER}-${Date.now()}` },
    tags: { name: 'POST /orders' },
  });
  if (check(res, { 'order 202': (r) => r.status === 202 })) {
    ordersAccepted.add(1);
  }
}

function fail(message) {
  throw new Error(message);
}
