# Circuit Breaker

## 1. What is the concept?

A circuit breaker stops calls to a dependency that is failing, returns immediately, and probes periodically for recovery.

## 2. Why is it required?

Slow failures are worse than fast ones. Waiting 30 seconds on a dead service holds connections and memory until the caller fails as well.

## 3. Business problem it solves

It contains an incident to one capability. Recommendations disappear, and checkout keeps working.

## 4. Architecture and design

| State | Behaviour | Transition |
|---|---|---|
| Closed | Calls pass, outcomes recorded | Opens at the failure or slow-call threshold |
| Open | Calls rejected at once | Half-open after the wait duration |
| Half-open | Limited trial calls | Closes or re-opens on the result |

Use one breaker per dependency (or per route), never a global one. The fallback must be honest: cached data marked stale, a reduced response, or a clear 503.

## 5. How it works internally

Resilience4j records outcomes in a sliding window, by count or time. It evaluates only after `minimumNumberOfCalls`, which prevents one failure out of one call from opening it.

```yaml
resilience4j:
  circuitbreaker:
    instances:
      payments:
        slidingWindowSize: 20
        minimumNumberOfCalls: 10
        failureRateThreshold: 50
        slowCallDurationThreshold: 1s
        slowCallRateThreshold: 80
        waitDurationInOpenState: 10s
        permittedNumberOfCallsInHalfOpenState: 3
```

In Spring Cloud Gateway a downstream 500 is a normal response, not an exception. List it in the filter's `statusCodes` to count it as a failure. The time limiter also defaults to 1 second, which surprises teams with slower endpoints.

## 6. Real-world enterprise example

A checkout called a fraud service that slowed to 20 s. With a breaker, orders under £50 proceeded with post-hoc review and larger orders were held. The rule came from the risk team, not from engineering.

## 7. Architecture diagram

```mermaid
stateDiagram-v2
  [*] --> Closed
  Closed --> Open: failure or slow rate above threshold
  Open --> HalfOpen: wait duration elapsed
  HalfOpen --> Closed: trial calls succeed
  HalfOpen --> Open: trial calls fail
```

## 8. Advantages and disadvantages

**Advantages**

- Fast failure frees resources
- Gives a struggling service room to recover

**Disadvantages**

- Thresholds need tuning with real traffic
- A bad fallback can hide an outage

## 9. Design considerations

- State is per gateway instance; instances open independently, which is normally acceptable.
- Exclude 4xx from failures, because a bad client should not open the circuit.
- Alert on state changes, and test fallbacks regularly.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Counting 404 or 400 as failure | One client opens the circuit for everyone |
| Returning 200 with empty data as fallback | Clients treat an outage as truth; mark degraded responses |
| Low-traffic route with a large window | It never opens; use a time window or lower minimum |

## 11. When to use and when not to use

**Good fit**

- Remote dependencies that can fail or slow independently
- Where a fallback or fast failure helps the caller

**Poor fit or caution**

- In-process calls
- As a substitute for timeouts, which the breaker relies on

## 12. Related practical labs

- [Lab 04 – Resilience and Circuit Breaker](../../labs/04-resilience-and-circuit-breaker/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **Why is a timeout needed with a breaker?**<br/>Without it slow calls never complete, so they are never recorded.
2. **Why half-open?**<br/>It tests recovery with limited traffic and avoids a surge.
3. **Gateway or service breaker?**<br/>Gateway for edge-to-service, service for its own dependencies; each protects its own resources.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
