// Module 7: Polyglot fit. Node owns aggregation and the edge; Spring Boot owns transactions and invariants.
// JVM map: the strangler route table below ~ Spring Cloud Gateway with a weighted predicate.
import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { once } from 'node:events';
import { createServer, type RequestListener } from 'node:http';
import type { AddressInfo } from 'node:net';
import { setTimeout as sleep } from 'node:timers/promises';
import Fastify from 'fastify';
import { z } from 'zod';
import { mapBounded } from './map-bounded.ts';

const closers: Array<() => unknown> = [];
async function stub(handler: RequestListener) {
  const server = createServer(handler).listen(0, '127.0.0.1');
  await once(server, 'listening');
  closers.push(() => server.close());
  return `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
}

// --- Stand-ins for two Spring Boot services, the monolith and the migrated catalog ---
const orders = await stub((req, res) => {
  const found = req.url === '/orders/o-1';
  res.writeHead(found ? 200 : 404, { 'content-type': found ? 'application/json' : 'application/problem+json' });
  res.end(JSON.stringify(found ? { id: 'o-1', totalCents: 1999, version: 7 } : { title: 'Order not found', status: 404 }));
});
let recommendationsSlow = false;
let monolithSlow = false;
const recommendations = await stub(async (_req, res) => {
  if (recommendationsSlow) await sleep(1_000, undefined, { ref: false });
  res.end(JSON.stringify(['sku-1', 'sku-2']));
});
const monolith = await stub(async (req, res) => {
  if (monolithSlow) await sleep(3_000, undefined, { ref: false });
  res.end(`monolith ${req.url}`);
});
const newCatalog = await stub((req, res) => res.end(`new-catalog ${req.url}`));

// --- The BFF ---
const Order = z.object({ id: z.string(), totalCents: z.number().int() }); // version is stripped, never leaked
const Recommendations = z.array(z.string());

const app = Fastify();
closers.push(() => app.close());

// An upstream failure is not our 500: a missed deadline is 504, an unreachable or invalid upstream is 502.
app.setErrorHandler((err, _req, reply) => {
  if (err instanceof Error && err.name === 'TimeoutError') return reply.code(504).send({ error: 'upstream timed out' });
  if (err instanceof z.ZodError || (err instanceof TypeError && err.message === 'fetch failed')) {
    return reply.code(502).send({ error: 'bad upstream' });
  }
  return reply.send(err);
});

app.get<{ Params: { id: string } }>('/bff/orders/:id', async (req, reply) => {
  const [order, recs] = await Promise.all([
    // Essential: its failure is our failure
    fetch(`${orders}/orders/${encodeURIComponent(req.params.id)}`, { signal: AbortSignal.timeout(800) }),
    // Optional: a tighter deadline and a fallback, so it can never take the page down
    fetch(`${recommendations}/for-order`, { signal: AbortSignal.timeout(150) })
      .then(async (r) => Recommendations.parse(await r.json()))
      .catch(() => null),
  ]);
  if (order.status === 404) return reply.code(404).send({ error: 'order not found' });
  if (!order.ok) return reply.code(502).send({ error: 'order service failed' });
  return { order: Order.parse(await order.json()), recommendations: recs ?? [], degraded: recs === null };
});

// --- The strangler: migrated prefixes move by percentage, everything else falls through ---
const routes = [{ prefix: '/catalog/', target: newCatalog, percent: 50 }];
// A stable hash keeps each user on one side; Math.random() would flip them on every request.
const bucket = (user: string) => createHash('sha256').update(user).digest().readUInt32BE() % 100;

// shortcut: GET only, use @fastify/http-proxy once writes move. Migrate reads first, because
// moving writes also means deciding which system owns the data.
app.get('/*', async (req, reply) => {
  const user = String(req.headers['x-user-id'] ?? 'anonymous'); // take this from a verified token in real life
  const route = routes.find((r) => req.url.startsWith(r.prefix) && bucket(user) < r.percent);
  // Concatenate onto a fixed origin. new URL(req.url, base) would let "//evil.example" change the host.
  const upstream = await fetch((route?.target ?? monolith) + req.url, { signal: AbortSignal.timeout(2_000) });
  return reply
    .code(upstream.status)
    .header('content-type', upstream.headers.get('content-type') ?? 'text/plain')
    .send(await upstream.text());
});

const base = await app.listen({ host: '127.0.0.1', port: 0 });
const read = async (path: string, user = 'u1') => {
  const res = await fetch(base + path, { headers: { 'x-user-id': user } });
  return { status: res.status, text: await res.text() };
};

try {
  const full = JSON.parse((await read('/bff/orders/o-1')).text);
  assert.deepEqual(full, {
    order: { id: 'o-1', totalCents: 1999 },
    recommendations: ['sku-1', 'sku-2'],
    degraded: false,
  });
  console.log('1. aggregate:', JSON.stringify(full));

  recommendationsSlow = true;
  const t = performance.now();
  const degraded = JSON.parse((await read('/bff/orders/o-1')).text);
  assert.equal(degraded.degraded, true);
  assert.equal(degraded.order.id, 'o-1');
  console.log(`2. recommendations hung: order still served, degraded, in ${Math.round(performance.now() - t)}ms`);

  assert.equal((await read('/bff/orders/nope')).status, 404);
  console.log('3. essential dependency said 404: passed on as 404, not 500');

  const users = Array.from({ length: 200 }, (_, i) => `user-${i}`);
  const split = () =>
    mapBounded(users, 10, async (u) => (await read('/catalog/1', u)).text.split(' ')[0], AbortSignal.timeout(30_000));
  const before = await split();
  assert.deepEqual(await split(), before);
  const moved = before.filter((s) => s === 'new-catalog').length;
  assert.ok(moved > 70 && moved < 130);
  assert.equal((await read('/billing/1')).text, 'monolith /billing/1');
  console.log(`4. strangler at 50%: ${moved} of 200 users on new-catalog, same users on repeat; /billing on monolith`);

  routes[0]!.percent = 0;
  assert.ok((await split()).every((s) => s === 'monolith'));
  console.log('5. rollback: percent=0 sent everyone back to the monolith');

  monolithSlow = true;
  assert.equal((await read('/billing/1')).status, 504);
  console.log('6. monolith hung: 504 at our deadline, not a 500');
} finally {
  for (const close of closers) await close();
}
