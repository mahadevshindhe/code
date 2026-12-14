import { test } from "node:test";
import assert from "node:assert/strict";
import { setTimeout as sleep } from "node:timers/promises";
import { monitorEventLoopDelay } from "node:perf_hooks";
import { AsyncLocalStorage } from "node:async_hooks";
import { z } from "zod";
import { KeyedMutex, mapLimit, retry, TimeoutError, withTimeout } from "./async-tools.ts";

test("5.1 event loop order", async () => {
  const order: string[] = [];
  setTimeout(() => order.push("timeout"), 0);
  setImmediate(() => order.push("immediate"));
  Promise.resolve().then(() => order.push("promise"));
  queueMicrotask(() => order.push("microtask"));
  process.nextTick(() => order.push("nextTick"));
  order.push("sync");
  await sleep(20);
  // sync first. We are already inside a promise job (an async test), so the microtask queue
  // drains before the nextTick queue. From plain top-level CommonJS code, nextTick would come first.
  // (timeout vs immediate order is not guaranteed outside an I/O callback, so compare as a set)
  assert.deepEqual(order.slice(0, 4), ["sync", "promise", "microtask", "nextTick"]);
  assert.deepEqual(order.slice(4).sort(), ["immediate", "timeout"]);
});

test("5.2 CPU work blocks the event loop", async () => {
  const h = monitorEventLoopDelay({ resolution: 10 });
  h.enable();
  let ticks = 0;
  const t = setInterval(() => ticks++, 10);
  await sleep(30);                                  // let the monitor and the interval start
  ticks = 0;
  const end = Date.now() + 200;
  while (Date.now() < end) { /* busy: 200 ms of synchronous work */ }
  const ticksDuringBusy = ticks;
  await sleep(50);
  clearInterval(t);
  h.disable();
  assert.equal(ticksDuringBusy, 0);                                   // not one timer fired
  assert.ok(h.max / 1e6 >= 150, `max loop delay ${h.max / 1e6} ms`);  // histogram is in ns
});

test("5.3 lost update across await, fixed with a per-key mutex", async () => {
  const db = new Map([["acc-1", 100]]);
  async function withdrawNaive(id: string, amount: number) {
    const balance = db.get(id)!;
    await sleep(5);                                // e.g. a call to a fraud service
    db.set(id, balance - amount);
  }
  await Promise.all([withdrawNaive("acc-1", 30), withdrawNaive("acc-1", 50)]);
  assert.equal(db.get("acc-1"), 50);               // lost update: should be 20

  db.set("acc-1", 100);
  const mutex = new KeyedMutex();
  await Promise.all([30, 50].map(a => mutex.run("acc-1", () => withdrawNaive("acc-1", a))));
  assert.equal(db.get("acc-1"), 20);
});

test("5.4 bounded concurrency keeps order", async () => {
  let inFlight = 0, peak = 0;
  const out = await mapLimit([50, 10, 30, 5, 20, 1], 2, async (ms, i) => {
    inFlight++; peak = Math.max(peak, inFlight);
    await sleep(ms);
    inFlight--;
    return i;
  });
  assert.deepEqual(out, [0, 1, 2, 3, 4, 5]);
  assert.equal(peak, 2);
  await assert.rejects(mapLimit([1], 0, async x => x), RangeError);
});

test("5.5 timeouts and cancellation reach the operation", async () => {
  let sawAbort = false;
  const slow = async (signal: AbortSignal) => {
    try { await sleep(1_000, undefined, { signal }); return "done"; }
    catch (e) { sawAbort = signal.aborted; throw e; }
  };
  await assert.rejects(withTimeout(slow, 30), TimeoutError);
  await sleep(5);
  assert.equal(sawAbort, true);                                       // the work stopped, not just the wait

  const caller = new AbortController();
  const p = withTimeout(slow, 1_000, caller.signal);
  caller.abort(new Error("client disconnected"));
  await assert.rejects(p, /client disconnected/);

  assert.equal(await withTimeout(async () => "fast", 100), "fast");
});

test("5.6 partial results with allSettled", async () => {
  const profile = async () => ({ name: "Asha" });
  const orders = async () => [{ id: "o1" }];
  const recommendations = async (): Promise<string[]> => { throw new Error("recs down"); };

  const [p, o, r] = await Promise.allSettled([profile(), orders(), recommendations()]);
  const page = {
    profile: p.status === "fulfilled" ? p.value : null,
    orders: o.status === "fulfilled" ? o.value : [],
    recommendations: r.status === "fulfilled" ? r.value : [],
    degraded: [p, o, r].some(x => x.status === "rejected"),
  };
  assert.deepEqual(page, { profile: { name: "Asha" }, orders: [{ id: "o1" }], recommendations: [], degraded: true });
});

test("5.7 retry with backoff", async () => {
  class Transient extends Error {}
  const noSleep = async () => {};
  const isRetryable = (e: unknown) => e instanceof Transient;

  let calls = 0;
  const value = await retry(async () => { if (++calls < 3) throw new Transient("503"); return "ok"; },
    { attempts: 5, baseMs: 100, isRetryable, sleep: noSleep });
  assert.deepEqual([value, calls], ["ok", 3]);

  calls = 0;
  await assert.rejects(retry(async () => { calls++; throw new Transient("503"); }, { attempts: 3, baseMs: 1, isRetryable, sleep: noSleep }));
  assert.equal(calls, 3);                                             // gave up after `attempts`

  calls = 0;
  await assert.rejects(retry(async () => { calls++; throw new Error("400 bad request"); }, { attempts: 3, baseMs: 1, isRetryable, sleep: noSleep }));
  assert.equal(calls, 1);                                             // never retried
});

test("5.8 typed config fails fast with every problem", () => {
  const Env = z.object({
    PORT: z.coerce.number().int().min(1).max(65535).default(3000),
    DATABASE_URL: z.url(),
    FEATURE_X: z.stringbool().default(false),
  });
  const cfg = Env.parse({ DATABASE_URL: "postgres://db:5432/shop", FEATURE_X: "false" });
  assert.deepEqual(cfg, { PORT: 3000, DATABASE_URL: "postgres://db:5432/shop", FEATURE_X: false });
  assert.equal(Boolean("false"), true);                               // the trap stringbool avoids

  const bad = Env.safeParse({ PORT: "99999", DATABASE_URL: "not a url", FEATURE_X: "maybe" });
  assert.equal(bad.success, false);
  if (!bad.success) assert.deepEqual(bad.error.issues.map(i => i.path[0]).sort(), ["DATABASE_URL", "FEATURE_X", "PORT"]);
});

test("5.9 request context without passing it around", async () => {
  const ctx = new AsyncLocalStorage<{ requestId: string }>();
  const lines: string[] = [];
  const log = (msg: string) => lines.push(`${ctx.getStore()?.requestId ?? "-"} ${msg}`);

  const repo = async () => { await sleep(3); log("query"); };
  const service = async () => { await sleep(1); await repo(); };
  const handler = async () => { log("start"); await service(); log("end"); };

  await Promise.all([ctx.run({ requestId: "req-A" }, handler), ctx.run({ requestId: "req-B" }, handler)]);
  log("outside");
  assert.deepEqual(lines.filter(l => l.startsWith("req-A")), ["req-A start", "req-A query", "req-A end"]);
  assert.deepEqual(lines.filter(l => l.startsWith("req-B")), ["req-B start", "req-B query", "req-B end"]);
  assert.equal(lines.at(-1), "- outside");
});
