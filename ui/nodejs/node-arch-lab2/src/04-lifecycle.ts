// Module 4: HTTP & lifecycle. JVM map: Fastify ~ Spring MVC + Jackson + Bean Validation,
// /livez and /readyz ~ Actuator probes, buildApp() ~ a composition root instead of component scanning.
import assert from 'node:assert/strict';
import { setTimeout as sleep } from 'node:timers/promises';
import { buildApp } from './server.ts';

let charges = 0;
let failNext = false;
const { app, shutdown } = buildApp({
  charge: async (p) => {
    charges++;
    await sleep(400);
    if (failNext) {
      failNext = false;
      throw new Error('provider down');
    }
    return { paymentId: `pay-${charges}`, amountCents: p.amountCents };
  },
  drainDelayMs: 200,
  closeTimeoutMs: 5_000,
});
const base = await app.listen({ host: '127.0.0.1', port: 0 });
const pay = (key: string, body: unknown) =>
  fetch(`${base}/payments`, {
    method: 'POST',
    headers: { 'content-type': 'application/json', 'idempotency-key': key },
    body: JSON.stringify(body),
  });
const body = { account: 'acc-1', amountCents: 500 };

// 1. Idempotency: one charge, whatever the client retries
const first = pay('key-00001', body);
await sleep(100);
assert.equal((await pay('key-00001', body)).status, 409);
const receipt = await (await first).json();
const replay = await pay('key-00001', body);
assert.equal(replay.headers.get('idempotent-replay'), 'true');
assert.deepEqual(await replay.json(), receipt);
assert.equal((await pay('key-00001', { ...body, amountCents: 999 })).status, 422);
assert.equal(charges, 1);
console.log('1. idempotency: in-flight=409, retry=replayed, different body=422, charged once');

// 2. A failure must not be remembered as the answer
failNext = true;
assert.equal((await pay('key-00002', body)).status, 500);
assert.equal((await pay('key-00002', body)).status, 201);
console.log('2. failed charge: key released, retry succeeded');

// 3. Validation happens before the handler runs
assert.equal((await pay('key-00003', { account: 'a', amountCents: '500' })).status, 400);
assert.equal((await pay('key-00003', { ...body, admin: true })).status, 400);
console.log('3. validation: string amount=400, unknown field=400');

// 4. Drain with a request in flight. emit() because Windows cannot deliver a real SIGTERM.
process.once('SIGTERM', () => void shutdown());
const inFlight = pay('key-00004', body);
await sleep(50);
process.emit('SIGTERM');
assert.equal((await fetch(`${base}/readyz`)).status, 503);
assert.equal((await fetch(`${base}/livez`)).status, 200);
assert.equal((await inFlight).status, 201);
await shutdown(); // returns the drain already running
await assert.rejects(fetch(`${base}/livez`));
console.log('4. SIGTERM: readyz=503, livez=200, in-flight request finished, then port closed');
