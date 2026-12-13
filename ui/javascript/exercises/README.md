# Exercises

Attempt each exercise before reading or writing a solution. Add your solutions under `exercises/solutions/`.

1. **Value semantics:** Write examples showing `===`, `Object.is`, coercion, `NaN`, and nullish defaults. Explain each result.
2. **Data transformation:** Given orders, calculate total revenue by customer using `map`, `filter`, and `reduce`.
3. **Closure:** Implement a rate limiter that allows N calls per time window. Inject the clock so it is testable.
4. **Object model:** Implement a `Money` value object using integer minor units and currency.
5. **Async fan-out:** Call 100 simulated endpoints with concurrency limited to 5. Preserve result order and capture individual failures.
6. **Cancellation:** Implement a fetch wrapper with timeout and caller cancellation using `AbortController`.
7. **Node streams:** Read a large newline-delimited JSON file and count records without loading the whole file into memory.
8. **HTTP API:** Build a CRUD API with validation, consistent errors, pagination, and tests.
9. **Security:** Demonstrate why rendering untrusted text with `innerHTML` is unsafe; replace with safe DOM APIs.
10. **Architecture:** Design an order service with database + message broker. Explain transaction boundary, outbox, idempotency, retries, and observability.
