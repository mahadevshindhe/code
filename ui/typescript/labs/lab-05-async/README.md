# Lab 05 – Runtime and async patterns (topics 36–39, 42)

Docs: [05-runtime-async-services.md](../../docs/05-runtime-async-services.md)

Reference answers: `async-tools.ts` (the utilities) and `solutions.test.ts` (the checks). No network: slow dependencies are simulated with timers.

```bash
npx tsc -p .
node --test lab-05-async/solutions.test.ts
```

## Exercises

**5.1 Event loop order (topic 36).** Predict, then record, the order of: a `setTimeout(0)`, a `setImmediate`, a resolved promise's `.then`, `queueMicrotask`, `process.nextTick`, and a plain `console.log`.

**5.2 Blocking (topic 36).** Start a 10 ms interval timer, then run 200 ms of synchronous CPU work. How many ticks fired during the busy loop? Use `perf_hooks.monitorEventLoopDelay` to measure the delay.

**5.3 Race across `await` (topic 36).** Write a naive `withdraw` that reads a balance, `await`s, then writes. Run two withdrawals concurrently and show the lost update. Fix it with a per-key mutex (a promise chain).

**5.4 Bounded concurrency (topic 37).** Write `mapLimit(items, limit, fn)` that keeps the result order. Prove that no more than `limit` calls are in flight at once.

**5.5 Timeouts and cancellation (topic 37).** Write `withTimeout(op, ms, signal?)` that passes an `AbortSignal` to `op`, aborts on timeout **or** when the caller's signal aborts, and throws a `TimeoutError`. Show that the operation actually stops (it sees `signal.aborted`).

**5.6 `allSettled` (topic 37).** Call three "services" where one fails. Build a partial response from `Promise.allSettled` with typed fulfilled/rejected handling.

**5.7 Retry with backoff (topic 38).** Write `retry(op, { attempts, baseMs, isRetryable })` with full jitter. Show it retries a transient error, gives up after `attempts`, and never retries a non-retryable error.

**5.8 Typed config (topic 39).** Parse an env object with Zod: `PORT` coerced to a number with a default, `DATABASE_URL` as a URL, `FEATURE_X` as a real boolean from `"true"/"false"`. Show that bad config fails with **all** problems listed.

**5.9 Request context (topic 42).** Use `AsyncLocalStorage` to make a `requestId` visible in a logger, three `await`s deep, for two concurrent requests, without passing it as a parameter.

## Check yourself
- Why does one slow JSON parse hurt every request in the process? (topic 36)
- What happens to an un-awaited promise that rejects? (topic 37)
- Why do retries need idempotency? (topic 38)
