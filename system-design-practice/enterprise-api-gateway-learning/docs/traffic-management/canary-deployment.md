# Canary Deployment

## 1. What is the concept?

A progressive release that sends a small share of traffic to the new version, compares it with the old, and expands or reverts on evidence.

## 2. Why is it required?

Tests cannot reproduce production data, traffic mix and dependencies. A canary finds those faults with limited exposure.

## 3. Business problem it solves

Fewer customer-visible incidents and more frequent releases, because each one risks less.

## 4. Architecture and design

A canary needs four elements: **splitting**, **version-labelled metrics**, **a decision rule** and **automatic rollback**. Without the decision rule it is only a slow deployment.

Example plan: 1% for 10 min, 5% for 20 min, 25% for 30 min, 50% for 30 min, 100%. Proceed if the canary's 5xx rate is at most 0.5 percentage points above baseline and its p95 is at most 1.2 × baseline.

## 5. How it works internally

Compare the canary with a **baseline running at the same time**, not with yesterday, so daily patterns cancel out. Ideally the baseline is a freshly started set of old-version instances, so that cold caches affect both.

```promql
sum(rate(spring_cloud_gateway_requests_seconds_count{routeId="orders-canary",status=~"5.*|INTERNAL_SERVER_ERROR|BAD_GATEWAY|SERVICE_UNAVAILABLE"}[5m]))
/
sum(rate(spring_cloud_gateway_requests_seconds_count{routeId="orders-canary"}[5m]))
```

## 6. Real-world enterprise example

An order-service canary at 5% showed normal error rates but 40% higher p95. The cause was a missing index used by one large merchant. Rollback took one weight change, and the merchant noticed nothing.

## 7. Architecture diagram

```mermaid
flowchart LR
  D["Deploy v2 at 0%"] --> S1["1%"] --> E1{"Healthy?"}
  E1 -->|yes| S2["5%"] --> E2{"Healthy?"}
  E2 -->|yes| S3["25%"] --> E3{"Healthy?"}
  E3 -->|yes| S4["100%, retire v1"]
  E1 & E2 & E3 -->|no| R["Weight to 0%<br/>automatic rollback"]
```

## 8. Advantages and disadvantages

**Advantages**

- Limited exposure with real evidence
- Rollback is a configuration change

**Disadvantages**

- Longer releases with two live versions
- Requires good metrics and sufficient traffic

## 9. Design considerations

- Include business metrics, such as payment acceptance, as well as HTTP errors.
- Watch the canary's effect on shared dependencies.
- Set a maximum duration, so a half-finished canary does not linger.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Watching a dashboard by eye | Inconsistent decisions; codify thresholds |
| Comparing with total traffic | The canary's failures are diluted; compare per version |
| Canarying gateway config differently from code | Treat config as a release |

## 11. When to use and when not to use

**Good fit**

- High-traffic services with version-labelled metrics
- Changes with uncertain performance

**Poor fit or caution**

- Low-traffic internal tools; use blue-green
- Breaking contract changes; use versioning

## 12. Related practical labs

- [Lab 09 – Canary and Blue-Green](../../labs/09-canary-and-blue-green/README.md)
- [Lab 10 – Observability](../../labs/10-observability/README.md)

## 13. Interview questions

1. **What decides promotion?**<br/>Predefined thresholds on error rate, latency and business metrics against a concurrent baseline.
2. **The canary is healthy but the database is not. What now?**<br/>Roll back; shared-dependency impact is part of canary health.
3. **Canary or feature flag?**<br/>Canary validates a deployable; a flag controls a feature per user. They complement each other.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
