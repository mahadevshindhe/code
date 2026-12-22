# Circuit Breaker with Resilience4j

> Status: DONE. Notes only, no runnable code.

## 1. Concept

A **circuit breaker** wraps calls to a dependency and watches the results. When too many fail or are too slow, it **opens** and rejects further calls immediately, without touching the network. After a pause it lets a few trial calls through to see whether the dependency has recovered.

```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> OPEN: failure rate or slow-call rate reaches threshold
    OPEN --> HALF_OPEN: wait duration elapsed
    HALF_OPEN --> CLOSED: trial calls healthy
    HALF_OPEN --> OPEN: trial calls still failing
```

| State | What happens to calls |
|---|---|
| **CLOSED** | All pass through; outcomes are recorded |
| **OPEN** | All rejected at once with `CallNotPermittedException` |
| **HALF_OPEN** | A limited number pass as trials; the rest are rejected |

Resilience4j also has special states: `DISABLED` (always allow), `FORCED_OPEN` (always reject) and `METRICS_ONLY` (record but never open, useful for tuning).

The name comes from electrical fuses: sacrifice one circuit to protect the house.

## 2. Why It Matters for an Architect

- **Slow is worse than down.** A dead dependency fails at once. A slow one holds your threads and connections until your service also stops responding.
- **It stops cascading failure.** Trouble in one service stays there.
- **It gives the dependency room to recover** instead of hitting it with full load while it restarts.
- **It forces a product decision.** What should users see when recommendations, or payments, are unavailable?
- **It is not a substitute for timeouts.** A breaker only learns about a slow call when that call finishes, so a call without a timeout may never be recorded.

## 3. Scenario: A Cascading Failure

Checkout calls Reviews, a minor feature. Reviews becomes slow, and each call hangs for 30 s.

```mermaid
flowchart LR
    U["Users"] --> C["Checkout<br/>200 threads"]
    C -->|"50 calls/s,<br/>30 s each"| R["Reviews<br/>slow"]
    C --> P["Payments<br/>healthy"]
    R -.->|"holds threads"| C
    C -.->|"no threads left:<br/>everything fails"| U
```

By [Little's Law](../../01-fundamentals/latency-vs-throughput), concurrency = arrival rate × latency:

- Normal: 50/s × 0.1 s = **5 threads**
- Slow: 50/s × 30 s = **1,500 threads** needed, but only 200 exist, so the pool is empty after about **4 seconds**

Checkout is now down because of reviews. With a breaker:

```mermaid
sequenceDiagram
    participant C as Checkout
    participant CB as Circuit breaker
    participant R as Reviews
    C->>CB: get reviews
    CB->>R: call
    R--xCB: timeout after 1 s
    Note over CB: failures reach 50 % of the window: OPEN
    C->>CB: get reviews
    CB-->>C: rejected instantly
    C->>C: fallback: show page without reviews
    Note over CB: 10 s later: HALF_OPEN
    C->>CB: get reviews
    CB->>R: trial call
    R-->>CB: OK
    Note over CB: trials healthy: CLOSED
```

## 4. Scenario: How the Failure Rate Is Calculated

| Window type | Looks at | Choose when |
|---|---|---|
| `COUNT_BASED` | The last N calls | Traffic is steady |
| `TIME_BASED` | Calls in the last N seconds | Traffic varies a lot |

**Worked example** with window size 10, minimum calls 5, threshold 50 %:

| Call | Result | Recorded | Failure rate | State |
|---|---|---|---|---|
| 1–3 | ✔ ✔ ✘ | 3 | not evaluated (fewer than 5) | CLOSED |
| 4 | ✘ | 4 | not evaluated | CLOSED |
| 5 | ✔ | 5 | 2/5 = 40 % | CLOSED |
| 6 | ✘ | 6 | 3/6 = **50 %** | **OPEN** |

`minimumNumberOfCalls` prevents one failure out of one call from counting as "100 % failing". The default is **100**, so a low-traffic service that keeps the default may take a very long time to react.

### Settings

| Property | Default | Guidance |
|---|---|---|
| `slidingWindowSize` | 100 | Cover several seconds of normal traffic |
| `minimumNumberOfCalls` | 100 | Lower it for low-traffic dependencies |
| `failureRateThreshold` | 50 % | Above the normal error rate, with margin |
| `slowCallDurationThreshold` | 60 s | Lower it: somewhat above normal p99 and **below the timeout** |
| `slowCallRateThreshold` | 100 % | 50–80 % so slowness also opens the breaker |
| `waitDurationInOpenState` | 60 s | Typical recovery time; 5–30 s is common |
| `permittedNumberOfCallsInHalfOpenState` | 10 | Enough to judge, few enough to be gentle |

### What counts as a failure?

| Outcome | Count it? | Why |
|---|---|---|
| Timeout, connection refused, 5xx | Yes | The dependency is unhealthy |
| 400, 404, 422 | No | The dependency works; the request was wrong |
| 429 | Usually yes | It is overloaded: back off |
| Business result such as "card declined" | No | A valid answer |

If 404s count as failures, one client asking for missing items can open the breaker for everyone.

## 5. Scenario: Choosing a Fallback

```mermaid
flowchart TB
    F["Call rejected or failed"] --> Q1{"Is it a read<br/>or a write?"}
    Q1 -->|read| Q2{"Is stale data<br/>acceptable?"}
    Q2 -->|yes| S["Return cached value"]
    Q2 -->|no| Q3{"Is this part<br/>optional?"}
    Q3 -->|yes| D["Default or hide the section"]
    Q3 -->|no| E["Fail fast with a clear 503"]
    Q1 -->|write| Q4{"Can it be<br/>done later?"}
    Q4 -->|yes| QU["Store durably, process later,<br/>return 202 Accepted"]
    Q4 -->|no| E
```

| Dependency | Good fallback | Dangerous fallback |
|---|---|---|
| Recommendations | Best sellers | — |
| Exchange rate | Last known rate, marked with its age | Rate of 1.0 |
| Stock level | "Check availability at checkout" | "In stock" |
| Fraud check | Queue for manual review | "Not fraud" |
| Payment | Tell the user, let them retry safely | "Paid" |

A fallback must never invent a fact. It should also not depend on the same thing that just failed, and it should emit a metric. A silent fallback can hide an outage for days.

## 6. Scenario: Combining with Other Patterns

Resilience4j's documented annotation order is:

```
Retry ( CircuitBreaker ( RateLimiter ( TimeLimiter ( Bulkhead ( Function ) ) ) ) )
```

```mermaid
flowchart LR
    C["Caller"] --> R["Retry"] --> CB["Circuit<br/>breaker"] --> RL["Rate<br/>limiter"] --> TL["Time<br/>limiter"] --> BH["Bulkhead"] --> F["Remote call"]
```

Consequences to know:

- **Every attempt is recorded by the breaker**, because Retry is on the outside.
- **Do not retry `CallNotPermittedException`.** The breaker is open, so waiting 200 ms will not help. Add it to the retry's ignored exceptions.
- **Put the fallback on the outermost annotation (Retry).** A fallback on `@CircuitBreaker` turns the exception into a normal return value, so Retry sees success and never retries.
- To change the order, set the `*AspectOrder` properties (a higher value has higher priority) or compose decorators in code.

Details of the other patterns are in [Retry, Timeout and Bulkhead](../retry-timeout-bulkhead).

**Breakers are local.** Each instance keeps its own state, so with 10 pods some may be open and others closed. That is normally fine and needs no coordination. Alert on the aggregate, not on a single pod.

**One breaker per dependency**, not one for the whole service. If one endpoint of a dependency is much slower than the others, give it its own breaker.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Sensitive vs tolerant threshold | Reacts quickly; may open on a brief blip | Stable; slower protection |
| Short vs long open period | Recovers quickly; keeps probing a sick service | Gentler; users see the fallback for longer |
| Count vs time window | Simple and predictable memory | Follows changing traffic |
| Fallback vs fail fast | Better experience; may hide problems | Honest and simple |
| Library vs [mesh](../service-mesh) | Business fallbacks, per operation | No code; works per instance, no fallback |
| Per endpoint vs per dependency | Precise; more to configure and watch | Simple; one bad endpoint blocks the good ones |

## 8. Anti-patterns

- **No timeout underneath:** calls hang and the breaker never sees them finish.
- **Counting 4xx as failures.**
- **One shared breaker for all dependencies.**
- **Default settings on a low-traffic service:** 100 calls may take hours.
- **Slow-call threshold above the timeout:** it can never trigger.
- **Fallback that calls another fragile service** without its own protection.
- **Self-invocation:** calling an annotated method from the same class bypasses the Spring proxy, so nothing is protected.
- **Breaker in the liveness probe:** Kubernetes restarts healthy pods because a *dependency* is down.
- **Breaker around local code:** it is meant for remote calls, not in-memory logic.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Spring Boot 3 / 4 starter | `resilience4j-spring-boot3` / `resilience4j-spring-boot4` (since 2.4.0), plus Spring AOP and Actuator |
| Vendor-neutral API | Spring Cloud Circuit Breaker |
| At the edge | Spring Cloud Gateway `CircuitBreaker` filter |
| Metrics | Micrometer: `resilience4j.circuitbreaker.state`, `.calls`, `.not.permitted.calls` |
| Testing failures | WireMock delays, Toxiproxy, Testcontainers |

```yaml
resilience4j:
  circuitbreaker:
    instances:
      reviews:
        sliding-window-type: TIME_BASED
        sliding-window-size: 10                # seconds
        minimum-number-of-calls: 20
        failure-rate-threshold: 50
        slow-call-duration-threshold: 800ms    # the HTTP read timeout is 1s
        slow-call-rate-threshold: 60
        wait-duration-in-open-state: 10s
        permitted-number-of-calls-in-half-open-state: 5
        ignore-exceptions:
          - org.springframework.web.client.HttpClientErrorException   # 4xx, including 429
```

```java
@Service
class ReviewGateway {
    private static final Logger log = LoggerFactory.getLogger(ReviewGateway.class);
    private final ReviewClient client;       // HTTP client with connect and read timeouts

    ReviewGateway(ReviewClient client) { this.client = client; }

    @CircuitBreaker(name = "reviews", fallbackMethod = "noReviews")
    public Reviews forProduct(String sku) {
        return client.get(sku);
    }

    // Same parameters plus the exception. A narrower type is chosen first.
    Reviews noReviews(String sku, CallNotPermittedException open) {
        return Reviews.unavailable();        // expected while open; the metric covers it
    }

    Reviews noReviews(String sku, Exception e) {
        log.warn("reviews call failed for {}", sku, e);
        return Reviews.unavailable();
    }
}
```

The simple configuration above also ignores 429. To count it as a failure, use a `record-failure-predicate` that inspects the status code.

This fallback catches every exception, including the ignored ones. If a 404 should reach the caller, declare narrower fallback types.

## 10. Design Checklist

- [ ] Every wrapped call has a timeout
- [ ] One breaker per dependency (or per distinct endpoint)
- [ ] Client errors and business outcomes excluded from failures
- [ ] Slow-call threshold set, and lower than the timeout
- [ ] Minimum calls suits the actual traffic
- [ ] Fallback agreed with the product owner; it never invents facts
- [ ] Fallback on the outermost annotation when combined with Retry
- [ ] `CallNotPermittedException` is not retried
- [ ] State and rejected calls on a dashboard, with alerts
- [ ] Opening *and* recovery tested by injecting failure

---

## 11. Interview Questions

1. **What problem does a circuit breaker solve?**
   It stops a failing or slow dependency from exhausting the caller's resources, and gives the dependency time to recover.

2. **Describe the three states.**
   Closed passes and records calls. Open rejects immediately. Half-open allows a few trial calls that decide between closing and reopening.

3. **Circuit breaker vs retry?**
   Retry assumes the failure is brief and tries again. A breaker assumes it is not brief and stops trying. Together, retry handles blips and the breaker limits long outages.

4. **Why are timeouts still needed?**
   The breaker records completed calls. Without a timeout a call can hang indefinitely, holding a thread and never being counted.

5. **Which errors should not open the breaker?**
   Client errors such as 400 and 404, and valid business outcomes such as a declined card.

6. **Should breaker state be shared between instances?**
   Usually not. Local state is simple and fast, adds no new dependency, and each instance soon reaches the same conclusion.

7. **What does the half-open state prevent?**
   It prevents the full load from returning at once to a service that has only just recovered.

8. **Fallback on a payment call?**
   Never pretend success. Fail clearly, or record the request durably for later processing, using an [idempotency key](../../07-distributed-systems/idempotency) so that a retry cannot charge twice.

---

## 12. References

- Michael Nygard, *Release It!* (2nd ed., 2018), chapter on stability patterns
- Martin Fowler, *CircuitBreaker* (martinfowler.com, 2014)
- Resilience4j documentation: *CircuitBreaker* and *Spring Boot* (resilience4j.readme.io)
- Spring Cloud Circuit Breaker reference (docs.spring.io)
- Google, *Site Reliability Engineering*, chapter 22, *Addressing Cascading Failures*
- Microsoft Azure Architecture Center, *Circuit Breaker pattern*
