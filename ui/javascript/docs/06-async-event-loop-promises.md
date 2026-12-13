# 06 — Asynchronous JavaScript and event loop

## Core model

The call stack executes synchronous JavaScript. Host runtimes manage timers and I/O. Promise callbacks are queued as microtasks; timers and many I/O callbacks use task/event-loop phases.

`async` functions return promises. `await` pauses that async function's continuation; it does not block the entire JavaScript thread.

## Java comparison

- Java thread: independently scheduled execution path.
- JavaScript promise: eventual completion/failure value.
- `CompletableFuture`: useful conceptual comparison for composition, but JavaScript's event loop and scheduling semantics differ.
- Worker threads/Web Workers are used for CPU parallelism; async I/O alone is not CPU parallelism.

## Promise combinators

- `Promise.all`: fail-fast aggregate; rejects when one input rejects.
- `Promise.allSettled`: wait for every outcome.
- `Promise.race`: first settled outcome.
- `Promise.any`: first fulfilled outcome.

## Production concerns

Use timeouts, cancellation (`AbortController`), bounded concurrency, retry budgets, idempotency, and backpressure. Never create unbounded promise fan-out against a downstream service.
