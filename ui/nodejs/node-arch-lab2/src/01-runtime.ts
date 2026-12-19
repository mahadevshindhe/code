// Module 1: Runtime & concurrency. JVM map: one Netty event loop; await is the only suspension point.
import assert from 'node:assert/strict';
import { pbkdf2 } from 'node:crypto';
import { monitorEventLoopDelay, performance } from 'node:perf_hooks';
import { setTimeout as sleep } from 'node:timers/promises';
import { promisify } from 'node:util';
import { mapBounded } from './map-bounded.ts';

// 1. Scheduling order
const order: string[] = [];
setTimeout(() => order.push('timer'), 0);
Promise.resolve().then(() => order.push('microtask'));
order.push('sync');
await sleep(20);
console.log('1. order:', order.join(' -> '));
assert.deepEqual(order, ['sync', 'microtask', 'timer']);

// 2. Bounded fan-out: 50 calls, at most 5 in flight
let inFlight = 0, peak = 0, completed = 0;
const callDownstream = async (id: number, signal: AbortSignal) => {
  peak = Math.max(peak, ++inFlight);
  try {
    await sleep(50, undefined, { signal }); // stand-in for fetch(url, { signal })
    if (id === 999) throw new Error('downstream 500');
    completed++;
    return id * 2;
  } finally {
    inFlight--;
  }
};
const ids = Array.from({ length: 50 }, (_, i) => i);
let t = performance.now();
const out = await mapBounded(ids, 5, callDownstream, AbortSignal.timeout(5_000));
console.log(`2. fan-out: ${out.length} results, peak=${peak}, ${Math.round(performance.now() - t)}ms`);
assert.equal(peak, 5);
assert.deepEqual(out, ids.map((i) => i * 2));

// 3. One failure cancels the siblings and stops the queue
completed = 0;
await assert.rejects(mapBounded([999, ...ids], 5, callDownstream, AbortSignal.timeout(5_000)), /downstream 500/);
console.log(`3. failure: ${completed} of 50 siblings completed, inFlight=${inFlight}`);
assert.equal(inFlight, 0);

// 4. Deadline: the caller's budget cuts everything off
await assert.rejects(mapBounded(ids, 5, callDownstream, AbortSignal.timeout(120)));
console.log(`4. deadline: rejected, inFlight=${inFlight}`);
assert.equal(inFlight, 0);

// 5. libuv pool: 8 hashes on 4 threads finish in two waves
const hash = promisify(pbkdf2);
t = performance.now();
const finished = await Promise.all(
  Array.from({ length: 8 }, async () => {
    await hash('pw', 'salt', 300_000, 64, 'sha512');
    return Math.round(performance.now() - t);
  }),
);
console.log('5. libuv pool, finish times (ms):', finished.sort((a, b) => a - b).join(', '));

// 6. Stall: one synchronous loop delays every other request
const lag = monitorEventLoopDelay({ resolution: 10 });
lag.enable();
await sleep(50);
t = performance.now();
const victim = sleep(10).then(() => Math.round(performance.now() - t));
while (performance.now() - t < 300); // a big JSON.parse, a bad regex, a *Sync call
console.log(`6. stall: a 10ms timer fired after ${await victim}ms`);
await sleep(50);
lag.disable();
console.log(`   event-loop delay max=${Math.round(lag.max / 1e6)}ms`);
