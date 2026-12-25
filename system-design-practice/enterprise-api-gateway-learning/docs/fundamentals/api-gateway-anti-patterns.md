# API Gateway Anti-Patterns

## 1. What is the concept?

Designs that work in a demo and fail under organisational or production load: the **gateway monolith**, **edge-only security**, **shared fate**, **retry amplification**, **chatty hairpin** and **configuration by hand**.

## 2. Why is it required?

Gateway failures are platform-wide. Recognising the shape of a bad design in review costs far less than discovering it in an incident.

## 3. Business problem it solves

It prevents company-wide outages and release gridlock caused by a component that every product depends on.

## 4. Architecture and design

| Anti-pattern | Symptom | Better structure |
|---|---|---|
| Gateway monolith | Every feature needs a gateway release | Domain logic in services or a BFF |
| Edge-only security | Services accept any internal caller | Defence in depth, see [ADR-002](../architecture-decisions/adr-002-centralized-security.md) |
| Shared fate | One tenant's spike affects all | Quotas, bulkheads, separate gateways per traffic class |
| Retry amplification | Load rises as services slow down | Retry at one layer with a budget |
| Configuration by hand | Nobody knows why a route exists | Declarative config in Git |

## 5. How it works internally

**Retry amplification** is multiplicative. If client, gateway and service each make 3 attempts, one user action can produce 3 × 3 × 3 = 27 calls to the failing dependency, precisely when it can least absorb them.

**Shared fate** arises because routes share event loops, connection pools and memory. A slow upstream holds connections and buffers until unrelated routes starve.

## 6. Real-world enterprise example

A travel company added currency conversion, then loyalty points, then pricing rules to its gateway. Two years later, 11 teams queued for one weekly release, and a pricing bug caused an outage of login. Extracting the logic took two quarters.

## 7. Architecture diagram

```mermaid
flowchart LR
  U["1 user action"] --> C["Client<br/>3 attempts"]
  C --> G["Gateway<br/>3 attempts each"]
  G --> S["Service<br/>3 attempts each"]
  S --> D["Failing dependency<br/>up to 27 calls"]
  style D fill:#fde2e2,stroke:#b91c1c,color:#111
```

## 8. Advantages and disadvantages

**Advantages**

- A named list makes design reviews faster and less personal
- Most fixes are structural and do not depend on the product

**Disadvantages**

- Applied dogmatically, it blocks reasonable shortcuts in small systems
- Refactoring an established gateway monolith is slow

## 9. Design considerations

- Review gateway pull requests against one question: does this need domain knowledge?
- Load-test with one upstream artificially slow, not only with healthy services.
- Track the number of teams blocked on gateway releases as a health metric.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Fixing overload with a longer timeout | Holds more resources for longer; shed load instead |
| Treating the gateway as an ESB | Orchestration belongs in a workflow engine or service |
| Copying config between environments | Drift; promote one artefact with environment overlays |

## 11. When to use and when not to use

**Good fit**

- Use this list in design reviews and incident retrospectives
- Revisit it whenever a new filter or plugin is proposed

**Poor fit or caution**

- Do not use it to block an experiment with a defined end date

## 12. Related practical labs

- [Lab 04 – Resilience and Circuit Breaker](../../labs/04-resilience-and-circuit-breaker/README.md)
- [Lab 12 – Gateway High Availability](../../labs/12-gateway-high-availability/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **How would you spot a gateway monolith?**<br/>Domain vocabulary in filter names, database drivers in its dependencies, and product teams in its release approval.
2. **Calculate worst-case load from layered retries.**<br/>Multiply the attempts at each layer, then propose one retry layer with a budget.
3. **Is a shared gateway always wrong?**<br/>No. It is wrong without isolation: quotas, bulkheads, and separate instances for critical traffic.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
