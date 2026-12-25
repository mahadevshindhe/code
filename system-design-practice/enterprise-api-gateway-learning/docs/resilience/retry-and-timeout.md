# Retry and Timeout

## 1. What is the concept?

A **timeout** bounds how long a caller waits. A **retry** repeats a failed attempt in the expectation that the failure was transient.

## 2. Why is it required?

Networks drop connections and instances restart. Most such failures vanish on a second attempt, provided the operation can be repeated safely.

## 3. Business problem it solves

Fewer visible errors during deployments, without duplicate payments, which is the business risk of careless retries.

## 4. Architecture and design

| Operation | Retry? | Condition |
|---|---|---|
| GET, HEAD | Yes | On connect failure, 502, 503, 504 |
| PUT, DELETE | Usually | If the service is truly idempotent |
| POST payment | Only with an idempotency key | Server stores key and result |
| Any 4xx | No | Except 429, after `Retry-After` |

Retry at **one** layer. Usually that is the layer closest to the failure that knows idempotency.

## 5. How it works internally

Give each request a deadline and make each layer smaller than the one above: client 5 s, gateway 4 s, service 3 s, database 2 s. With retries, `attempts × per-try timeout + backoff` must fit within the gateway's budget. Two attempts of 1.5 s plus 100 ms fits in 4 s; three do not.

Use exponential backoff with **jitter**, otherwise clients retry in synchronised waves.

Filter order matters in Spring Cloud Gateway: `Retry` repeats all filters after it. With `CircuitBreaker` outside `Retry`, the breaker records one final outcome, but its time limiter must cover every attempt.

## 6. Real-world enterprise example

A gateway retried POST on 504. The payment service had completed the first request slowly, so customers were charged twice. The fix was an `Idempotency-Key` header stored with the result, and removal of POST from the retry methods.

## 7. Architecture diagram

```mermaid
sequenceDiagram
  participant C as Client
  participant G as Gateway
  participant P as Payment service
  C->>G: POST /payments, Idempotency-Key k1
  G->>P: Attempt 1
  P->>P: Charge, store k1 and result
  P--xG: Response lost, timeout
  G-->>C: 504
  C->>G: Retry with the same k1
  G->>P: Attempt 2
  P-->>G: Stored result, no new charge
  G-->>C: 201
```

## 8. Advantages and disadvantages

**Advantages**

- Hides transient faults from users
- Timeouts protect resources

**Disadvantages**

- Retries multiply load during incidents
- Buffering bodies for replay costs memory

## 9. Design considerations

- Add a retry budget, for example retries at most 10% of requests.
- Set connect timeouts short (under 1 s) and separately from response timeouts.
- Choose timeouts from the measured p99.9, not round numbers.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Retrying non-idempotent calls | Duplicate side effects; require an idempotency key |
| Outer timeout shorter than inner | Work continues after the client has gone |
| Retrying on an open circuit | Pointless load; treat it as final |

## 11. When to use and when not to use

**Good fit**

- Idempotent operations with transient errors
- Always set timeouts

**Poor fit or caution**

- No retries for overload responses without backoff
- No gateway retry for large uploads

## 12. Related practical labs

- [Lab 04 – Resilience and Circuit Breaker](../../labs/04-resilience-and-circuit-breaker/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **Client timeout is 3 s, gateway 10 s. What is wrong?**<br/>The gateway keeps working for a client that has gone; invert the budget.
2. **How do you make POST retryable?**<br/>An idempotency key persisted atomically with the effect, returning the stored result.
3. **What does jitter prevent?**<br/>Synchronised retry waves after a shared failure.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
