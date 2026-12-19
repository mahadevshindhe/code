# Architecture

A single Node.js process serves HTTP on the main thread and starts a worker
thread for each CPU-heavy job.

```mermaid
flowchart LR
  Client --> Server["server.ts: routing"]
  Server --> Context["context.ts: trace ID and logs"]
  Server --> Limiter["limiter.ts: 8 shared slots"]
  Limiter --> Orders["Simulated order and payment"]
  Limiter --> Worker["worker.ts: worker thread"]
  Server --> Streams["streams.ts: stream pipeline"]
```

## Java to Node.js

| Concern | Java/Spring | Here |
|---|---|---|
| Request context | `ThreadLocal` + MDC | `AsyncLocalStorage` |
| Limiting concurrency | `Semaphore` | `ConcurrencyLimiter` |
| Parallel calls | `CompletableFuture.allOf` | `Promise.all` |
| CPU-heavy work | Executor thread pool | `Worker`, one per job and not pooled |
| Streaming | Reactive Streams backpressure | `stream.pipeline()` |
| Graceful shutdown | `server.shutdown=graceful` | `SIGTERM`/`SIGINT` handlers |

## Request lifecycle

1. The server takes the trace ID from `x-trace-id` or generates a UUID.
2. `runWithContext` makes it available to all async work in the request.
3. During shutdown the request gets `503`; otherwise it is matched to a route.
4. Errors thrown by a route are logged as `request_failed` and returned as JSON.

## Components

**Context and logging (`context.ts`).** `logInfo` writes one JSON object per line
to stdout with `ts`, `level`, `traceId`, `event` and extra fields. Logs outside a
request use the trace ID `no-trace`.

**Limiter (`limiter.ts`).** One limiter is shared by the order and hash routes. An
order summary uses two slots and a hash job uses one, so long hash jobs can delay
order requests. Waiting tasks queue without a size limit.

**Order deadline (`server.ts`).** The 1.5 s signal is checked only once, after the
simulated order call. It does not interrupt work, and the payment call ignores it.

**Worker (`worker.ts`).** The same file is both launcher and worker, separated by
`isMainThread`. This keeps the event loop responsive, but each job pays thread
startup cost and has no timeout.

**Streams (`streams.ts`).** Source, transform and sink are joined by `pipeline()`,
which handles backpressure and cleanup. The HTTP route still holds the whole
request and result in memory, so it demonstrates the pattern rather than
streaming end to end.

## Shutdown

On `SIGTERM` or `SIGINT` the server stops accepting connections, answers requests
on already-open connections with `503`, and exits with code 0 once connections
close. After 10 seconds it exits with code 1. Windows cannot deliver `SIGTERM` to
Node.js gracefully, so use `Ctrl+C` there.

## Limits

| Limit | Value | Defined in |
|---|---|---|
| Concurrent limited tasks | 8 | `server.ts` |
| Request body | 64,000 bytes | `server.ts` |
| Order deadline | 1.5 s | `server.ts` |
| Hash iterations | 1–5,000,000 | `server.ts` |
| Shutdown timeout | 10 s | `server.ts` |

See the README for [known issues](../README.md#known-issues).
