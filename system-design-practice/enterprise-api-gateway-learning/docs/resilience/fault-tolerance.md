# Fault Tolerance

## 1. What is the concept?

The ability to deliver acceptable service while components fail. It combines redundancy, isolation, timeouts, retries, breakers and degraded modes into one design.

## 2. Why is it required?

Individual patterns interact. Retries can defeat breakers, and long timeouts can defeat bulkheads. Tolerance is a property of the combination.

## 3. Business problem it solves

It lets the business state in advance what customers can still do when something breaks, and meet its SLO without over-engineering everything.

## 4. Architecture and design

For each dependency record the failure mode, the reaction and the degraded result:

| Dependency | Reaction | Customer sees |
|---|---|---|
| Fraud scoring | Breaker, risk-based fallback | Small orders proceed |
| Catalogue | Serve cached data | Slightly stale prices, marked as such |
| Payment provider | Queue or decline honestly | "Payment pending" or a clear failure |
| Redis at gateway | Fail open, alert | Nothing |

Recommended composition from outside in: **rate limit → bulkhead → circuit breaker → retry → timeout → call**.

## 5. How it works internally

The order has reasons. The limiter discards excess cheaply. The bulkhead caps all concurrent work including retries. The breaker sees final outcomes and stops retries when open. The timeout applies to each attempt. Resilience4j's annotation default differs (retry outermost), so set the order deliberately and test it.

## 6. Real-world enterprise example

A mobility platform ran monthly failure drills. The first drill revealed that the "optional" promotions service was called synchronously during booking with no timeout. Fixing it took a day; finding it in production would have cost a weekend.

## 7. Architecture diagram

```mermaid
flowchart LR
  R["Request"] --> L["Rate limit"] --> B["Bulkhead"] --> CB{"Circuit closed?"}
  CB -->|no| F["Fallback or 503"]
  CB -->|yes| T["Retry"] --> TO["Per-try timeout"] --> S["Service"]
  S -->|"final failure"| F
```

## 8. Advantages and disadvantages

**Advantages**

- Failures become planned degraded modes
- Drills replace assumptions with evidence

**Disadvantages**

- More configuration, and more states to test
- Fallback paths rot when unused

## 9. Design considerations

- Classify dependencies as critical, degradable or optional, with product owners.
- Test failure by experiment: kill, delay, corrupt.
- Correlated failure (shared zone, config or library) defeats redundancy.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| All patterns on every call | Complexity without benefit; apply by dependency class |
| Untested fallback | It fails when first needed; exercise it in CI |
| Hiding degradation | Operators find out from customers; emit a metric |

## 11. When to use and when not to use

**Good fit**

- Any user-facing flow with several remote dependencies

**Poor fit or caution**

- Offline batch, where restart is simpler
- Before basic timeouts and monitoring exist

## 12. Related practical labs

- [Lab 04 – Resilience and Circuit Breaker](../../labs/04-resilience-and-circuit-breaker/README.md)
- [Lab 12 – Gateway High Availability](../../labs/12-gateway-high-availability/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **In which order do you compose the patterns, and why?**<br/>Limiter, bulkhead, breaker, retry, timeout; each protects the next and retries stay inside the breaker.
2. **How do you prove fault tolerance?**<br/>Defined hypotheses, fault injection under load, and SLO measurements.
3. **Which dependency should fail closed?**<br/>One guarding safety or money, such as authorisation or sanctions screening.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
