// Mixed traffic for the dashboards: 10 requests/s, some of them with client errors.
//   docker compose run --rm k6
import http from 'k6/http';

const api = `${__ENV.BASE_URL || 'http://gateway-service:8080'}/api/v1`;
const json = { headers: { 'Content-Type': 'application/json' } };

export const options = {
  scenarios: {
    mixed: { executor: 'constant-arrival-rate', rate: 10, timeUnit: '1s', duration: __ENV.DURATION || '10m', preAllocatedVUs: 20 },
  },
};

export default function () {
  const dice = Math.random();
  if (dice < 0.45) {
    http.get(`${api}/orders/1001`);
  } else if (dice < 0.5) {
    http.get(`${api}/orders/9999`); // 404
  } else if (dice < 0.95) {
    http.post(`${api}/payments`, '{"orderId":"1001","amount":"42.50","currency":"GBP"}', json);
  } else {
    http.post(`${api}/payments`, '{}', json); // 400
  }
}
