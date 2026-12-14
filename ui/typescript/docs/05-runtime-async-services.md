# Level 5 – Runtime, async and service design

Topics 36–42. Goal: design Node.js services in TypeScript that behave well under load, fail cleanly, and share typed contracts with their clients.

---

## 36. The event loop and Promises

**Concept.** Node runs your JavaScript on **one thread**, with an event loop that runs callbacks when I/O completes. A `Promise` represents a future value; `async/await` is syntax over Promises. Microtasks (Promise callbacks) run before the next macrotask (timers, I/O).

```
 ┌─► timers ─► pending I/O ─► poll (wait for I/O) ─► check (setImmediate) ─► close ─┐
 └───────────────── microtasks (Promises, queueMicrotask) drain between each step ──┘
```

**Example.**
```ts
setTimeout(() => console.log("timeout"), 0);
Promise.resolve().then(() => console.log("microtask"));
console.log("sync");
// sync, microtask, timeout
```

**Architect's view.** One thread means **CPU work blocks every request**. A 200 ms JSON transform blocks the whole process for 200 ms. Push CPU-heavy work to `worker_threads`, a separate service, or a queue. Scale Node by running more processes (containers, cluster), not more threads.

**Java comparison.** Close to a Netty or WebFlux event loop, or virtual threads with one carrier thread. There is no `synchronized` because there is no shared-memory parallelism in normal code, but there **are** race conditions between `await` points.

**Pitfalls.** Race conditions across `await`: read balance, `await` something, write balance. Another request can run in between. Use DB transactions, optimistic versioning, or a per-key queue.

---

## 37. Async patterns: concurrency, timeouts, cancellation

**Concept.** The standard tools:

| Need | Tool |
|---|---|
| Run in parallel, fail fast | `Promise.all` |
| Run in parallel, collect all outcomes | `Promise.allSettled` |
| First to finish | `Promise.race` / `Promise.any` |
| Cancellation | `AbortController` / `AbortSignal` (supported by `fetch`, `node:timers/promises`, many clients) |
| Timeout | `AbortSignal.timeout(ms)` |
| Bounded concurrency | a small limiter (or `p-limit`) |

**Example.**
```ts
async function fetchJson(url: string, signal?: AbortSignal): Promise<unknown> {
  const res = await fetch(url, { signal: AbortSignal.any([AbortSignal.timeout(2_000), ...(signal ? [signal] : [])]) });
  if (!res.ok) throw new Error(`GET ${url}: ${res.status}`);
  return res.json();
}

async function mapLimit<T, R>(items: readonly T[], limit: number, fn: (t: T) => Promise<R>): Promise<R[]> {
  const out = new Array<R>(items.length);
  let next = 0;
  const workers = Array.from({ length: Math.min(limit, items.length) }, async () => {
    while (next < items.length) { const i = next++; out[i] = await fn(items[i]!); }
  });
  await Promise.all(workers);
  return out;
}
```

**Architect's view.** Every outbound call needs a timeout, and every fan-out needs a concurrency limit; `Promise.all` over 10,000 items opens 10,000 sockets. Propagate an `AbortSignal` from the incoming request so work stops when the client disconnects.

**Pitfalls.** Floating promises: an un-awaited promise that rejects becomes an `unhandledRejection`, which **crashes** the Node process by default. Lint with `no-floating-promises` (topic 33).

---

## 38. Retries, idempotency and resilience

**Concept.** Retry only transient failures, with exponential backoff and jitter, under an overall deadline, and only for idempotent operations (or with an idempotency key). Circuit breakers stop calls to a dependency that is down.

**Example.**
```ts
async function retry<T>(op: (attempt: number) => Promise<T>, opts: { attempts: number; baseMs: number; isRetryable: (e: unknown) => boolean }): Promise<T> {
  for (let attempt = 1; ; attempt++) {
    try { return await op(attempt); }
    catch (e) {
      if (attempt >= opts.attempts || !opts.isRetryable(e)) throw e;
      const backoff = opts.baseMs * 2 ** (attempt - 1);
      await new Promise(r => setTimeout(r, Math.random() * backoff));   // full jitter
    }
  }
}
```

**Architect's view.** Same patterns as Resilience4j in Java. Libraries: `cockatiel` (policies: retry, circuit breaker, bulkhead, timeout), or the retry support built into AWS/GCP SDKs. Decide retry ownership per call path, otherwise retries multiply across layers (3 × 3 × 3 = 27 calls).

**Pitfalls.** Retrying a non-idempotent `POST /payments` charges twice. Send an `Idempotency-Key` header and store results server-side.

---

## 39. Typed configuration and environment

**Concept.** `process.env` values are all `string | undefined`. Parse them once at startup with a schema, fail fast on bad config, and pass a typed config object around.

**Example.**
```ts
import { z } from "zod";

const Env = z.object({
  NODE_ENV: z.enum(["development", "test", "production"]).default("development"),
  PORT: z.coerce.number().int().min(1).max(65535).default(3000),
  DATABASE_URL: z.url(),
  LOG_LEVEL: z.enum(["debug", "info", "warn", "error"]).default("info"),
});
export type Config = z.infer<typeof Env>;
export const loadConfig = (env: NodeJS.ProcessEnv = process.env): Config => Env.parse(env);
```
```bash
node --env-file=.env src/main.ts       # Node loads .env itself; no dotenv dependency needed
```

**Architect's view.** Config is a trust boundary (topic 22). Crashing at startup with "DATABASE_URL: invalid URL" beats failing on the first request in production. Never log the whole config object; secrets live in it.

**Pitfalls.** `Boolean("false") === true`. Parse booleans explicitly (for example `z.stringbool()` in Zod 4).

---

## 40. Typed API contracts end to end

**Concept.** The client and server must agree on the shape of every request and response. Three approaches:

| Approach | How | Best for |
|---|---|---|
| **Schema-first (OpenAPI)** | Write OpenAPI, generate TS types/clients (`openapi-typescript`, `orval`, `hey-api`) | public APIs, polyglot consumers (Java, mobile) |
| **Code-first** | Write Zod/TypeBox schemas in TS, generate OpenAPI from them | TS servers with external consumers |
| **TS-only RPC** | tRPC, oRPC, Hono RPC: client infers types straight from the server code | one team owning a TS frontend and backend in one monorepo |

**Example (code-first, shared package).**
```ts
// packages/contracts/orders.ts: used by both server and client
export const PlaceOrderRequest  = z.object({ customerId: z.uuid(), lines: z.array(OrderLineDto).min(1) });
export const PlaceOrderResponse = z.object({ orderId: z.string(), status: z.literal("placed") });
export type PlaceOrderRequest  = z.infer<typeof PlaceOrderRequest>;
export type PlaceOrderResponse = z.infer<typeof PlaceOrderResponse>;
```

**Architect's view.** For anything consumed outside the TS monorepo, keep **OpenAPI** (or AsyncAPI for events) as the published contract and generate from it or to it. TS-only RPC is great for productivity but couples client and server deployments tightly.

**Pitfalls.** Sharing **domain** types with clients instead of DTOs. The domain can then never change without breaking the API.

---

## 41. Service frameworks

**Concept.**

| Framework | Style | Notes |
|---|---|---|
| Node `http` | none | fine for tiny services and labs |
| Express 5 | minimal middleware | huge ecosystem; async errors handled since v5 |
| Fastify | plugins + JSON Schema | fast, schema-based validation and serialisation, good TS support |
| Hono | Web-standard `Request`/`Response` | runs on Node, Bun, Deno, edge workers; typed RPC client |
| NestJS | modules, DI, decorators | closest to Spring Boot; opinionated structure for large teams |

**Architect's view.** For a Java organization, NestJS feels familiar (modules, providers, guards, interceptors) and standardises structure across many teams. Fastify or Hono with plain ports-and-adapters (topic 25) is lighter and faster to start. Either way, keep the domain core framework-free so switching later is a matter of adapters.

**Pitfalls.** NestJS relies on legacy `experimentalDecorators` and `emitDecoratorMetadata`, which are not erasable. Such code cannot run through Node's type stripping and needs `tsc` or swc to build. TC39 standard decorators (supported since TS 5.0) are different and do not emit metadata.

---

## 42. Observability

**Concept.** Structured JSON logs, metrics and traces, correlated by a trace ID. In Node, **OpenTelemetry** auto-instruments HTTP, databases and queues. `AsyncLocalStorage` carries request context (trace ID, tenant, user) across `await` without passing it explicitly.

**Example.**
```ts
import { AsyncLocalStorage } from "node:async_hooks";
const ctx = new AsyncLocalStorage<{ requestId: string }>();

function log(level: "info" | "error", msg: string, fields: Record<string, unknown> = {}) {
  console.log(JSON.stringify({ ts: new Date().toISOString(), level, msg, requestId: ctx.getStore()?.requestId, ...fields }));
}

// per request:
ctx.run({ requestId: crypto.randomUUID() }, () => handle(req, res));
```

**Architect's view.** Use `pino` for logs (fast, JSON) and the OpenTelemetry Node SDK for traces/metrics, loaded before the app (`node --import ./otel.ts src/main.ts`). Track event-loop delay (`perf_hooks.monitorEventLoopDelay`): it is the Node-specific saturation signal, like thread-pool exhaustion in Java.

**Pitfalls.** Logging full request bodies leaks personal data. Redact by field (`pino`'s `redact` option) at the logger, not at each call site.
