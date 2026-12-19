// Module 3: Request context & observability. JVM map: AsyncLocalStorage ~ ThreadLocal/MDC that
// follows the async call chain (closer to ScopedValue), so there is no finally { MDC.clear() }.
import assert from 'node:assert/strict';
import { AsyncLocalStorage } from 'node:async_hooks';
import { randomUUID } from 'node:crypto';
import { once } from 'node:events';
import { createServer } from 'node:http';
import type { AddressInfo } from 'node:net';
import { monitorEventLoopDelay, performance } from 'node:perf_hooks';
import { setTimeout as sleep } from 'node:timers/promises';

type Context = { correlationId: string };
const context = new AsyncLocalStorage<Context>();

const logged: Array<Record<string, unknown>> = []; // kept only so the demo can assert on it
function log(msg: string, fields: Record<string, unknown> = {}) {
  const entry = { time: new Date().toISOString(), level: 'info', ...context.getStore(), msg, ...fields };
  logged.push(entry);
  if (logged.length <= 3) console.log('  ', JSON.stringify(entry));
}

// Nobody passes the ID as an argument.
async function loadOrder(id: string) {
  await sleep(Math.random() * 20);
  log('order loaded', { orderId: id });
}

const server = createServer((req, res) => {
  const inbound = req.headers['x-correlation-id'];
  // Client-controlled value: accept only a safe shape, otherwise mint our own.
  const correlationId = typeof inbound === 'string' && /^[\w-]{1,64}$/.test(inbound) ? inbound : randomUUID();
  context.run({ correlationId }, async () => {
    res.setHeader('x-correlation-id', correlationId);
    await loadOrder(req.url!.slice(1));
    res.end();
  });
}).listen(0, '127.0.0.1');
await once(server, 'listening');
const base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;

// 1. 50 interleaved requests on one thread, no context bleed
console.log('1. structured logs (first 3 of 50):');
await Promise.all(
  Array.from({ length: 50 }, (_, i) => fetch(`${base}/${i}`, { headers: { 'x-correlation-id': `req-${i}` } })),
);
assert.equal(logged.length, 50);
for (const e of logged) assert.equal(e.correlationId, `req-${e.orderId}`);
const spoofed = await fetch(`${base}/x`, { headers: { 'x-correlation-id': 'bad id; drop' } });
assert.match(spoofed.headers.get('x-correlation-id')!, /^[0-9a-f-]{36}$/);
console.log('   50 of 50 logs carry the right ID; a malformed inbound ID was replaced');
server.close();

// 2. The classic leak: a callback queue runs your waiter in the RELEASER's context.
// Same bug as a ThreadLocal on a shared executor without a TaskDecorator.
const waiters: Array<() => void> = [];
const seen: Record<string, string | undefined> = {};
const record = (label: string) => () => void (seen[label] = context.getStore()?.correlationId);
context.run({ correlationId: 'tenant-A' }, () => {
  waiters.push(record('unbound'));
  waiters.push(AsyncLocalStorage.bind(record('bound')));
});
context.run({ correlationId: 'tenant-B' }, () => waiters.forEach((run) => run()));
console.log(`2. tenant-A's callback saw: unbound=${seen.unbound}, bound=${seen.bound}`);
assert.deepEqual(seen, { unbound: 'tenant-B', bound: 'tenant-A' });

// 3. The two Node-specific health metrics. Export both as gauges and alert on p99 lag.
const lag = monitorEventLoopDelay({ resolution: 10 });
lag.enable();
const start = performance.eventLoopUtilization();
for (let i = 0; i < 5; i++) {
  const until = performance.now() + 60;
  while (performance.now() < until); // hot handler
  await sleep(40);
}
const { utilization } = performance.eventLoopUtilization(start);
lag.disable();
console.log(`3. loop p99 lag=${Math.round(lag.percentile(99) / 1e6)}ms, utilization=${Math.round(utilization * 100)}%`);
assert.ok(lag.percentile(99) / 1e6 > 40);
