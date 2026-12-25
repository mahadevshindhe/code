# Gateway High Availability

## 1. What is the concept?

The ability of the gateway tier to keep serving within its SLO through the loss of an instance, zone, dependency or bad configuration.

## 2. Why is it required?

Platform availability cannot exceed that of the gateway. If the gateway offers 99.9% and a service 99.95%, clients see about 99.85%.

## 3. Business problem it solves

A gateway outage stops all channels at once: revenue, support and partner SLAs. The tier therefore needs a stricter objective than any single service behind it.

## 4. Architecture and design

- **N+1 across zones**: at least two instances in different zones, each zone sized for full load.
- **Stateless instances**: counters in Redis, sessions in tokens.
- **Independent data plane**: loss of etcd, a database or the Admin API must not stop traffic.
- **Progressive configuration rollout**: bad config reaches every healthy instance, so redundancy does not protect against it.

## 5. How it works internally

Liveness answers "should this process be restarted?" and must not check dependencies. Readiness answers "should it receive traffic?" and may fail during start-up or draining. On shutdown the instance fails readiness, waits for the load balancer to notice, finishes in-flight requests, then exits. Spring Boot provides graceful shutdown; the wait before it must be at least the LB's detection time (interval × failure threshold).

## 6. Real-world enterprise example

A payments provider had six gateway replicas and still went down for 18 minutes, because an invalid route template was pushed to all six at once. They now validate config in CI, deploy to one instance, compare error rates for five minutes, then continue.

## 7. Architecture diagram

```mermaid
flowchart TB
  LB["Load balancer<br/>readiness checks"] --> A & B
  subgraph Z1["Zone 1"]
    A["Gateway A"]
  end
  subgraph Z2["Zone 2"]
    B["Gateway B"]
  end
  A & B --> RC[("Redis replica set")]
  A & B --> SV["Services in both zones"]
  CFG["Versioned config"] -->|"step 1"| A
  CFG -->|"step 2, after checks"| B
```

## 8. Advantages and disadvantages

**Advantages**

- Instance and zone loss become routine
- Gateways can be upgraded in working hours

**Disadvantages**

- Roughly double the capacity cost with two zones
- Shared dependencies still correlate failures

## 9. Design considerations

- Calculate the detection time and compare it with your error budget.
- Test by killing instances under load, not by reading the diagram.
- Pin gateway instances apart with anti-affinity or placement rules.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Liveness probe checks Redis | A Redis blip restarts every gateway; keep liveness local |
| Replicas on one host | No protection from host loss |
| Shared config pushed everywhere at once | Stage it like code |

## 11. When to use and when not to use

**Good fit**

- Every production gateway
- Active-active across zones as the default

**Poor fit or caution**

- Multi-region active-active without a business case; data consistency costs dominate

## 12. Related practical labs

- [Lab 12 – Gateway High Availability](../../labs/12-gateway-high-availability/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **You have three replicas. Are you highly available?**<br/>Only if they sit in separate failure domains, config is staged and dependencies degrade safely.
2. **Describe a zero-downtime gateway deployment.**<br/>New instance ready, old fails readiness, waits for LB detection, drains, exits.
3. **How do you calculate serial availability?**<br/>Multiply the availabilities; 0.999 × 0.9995 is about 0.9985.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
