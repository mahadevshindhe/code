# API Governance

## 1. What is the concept?

The rules, automation and ownership that keep an API estate consistent, secure and evolvable across its lifecycle from design to retirement.

## 2. Why is it required?

Without governance, each team invents its own errors, pagination and versioning, and nobody can say who consumes an endpoint. That makes retirement impossible.

## 3. Business problem it solves

It shortens partner integration, reduces breaking changes and lets the business retire old APIs rather than paying to run them indefinitely.

## 4. Architecture and design

Govern through three gates, automated wherever possible:

| Stage | Rule | Enforcement |
|---|---|---|
| Design | OpenAPI contract, naming, error format | Linter in the pull request |
| Publish | Owner, authentication, quota, timeout present | Gateway configuration policy check |
| Run | SLO, consumer list, deprecation status | Dashboards and catalogue |

Prefer a **paved road** (templates that are compliant by default) over review boards.

## 5. How it works internally

The OpenAPI document is the source of truth. CI compares it with the previous version and fails on breaking changes: removed fields, new required inputs, narrowed types. Gateway configuration is generated from or validated against it. Consumer usage comes from gateway metrics labelled by consumer and version, which tells you when a version is safe to remove.

## 6. Real-world enterprise example

A telecom had 900 APIs and an architecture board with a six-week queue. Replacing the board with lint rules and a template covered most cases automatically, and the board kept only exceptions and cross-domain contracts.

## 7. Architecture diagram

```mermaid
flowchart LR
  D["OpenAPI change"] --> L["Lint and breaking-change check"]
  L -->|fail| D
  L -->|pass| R["Peer review"]
  R --> C["Config policy check<br/>owner, auth, quota, timeout"]
  C --> G["Gateway rollout"]
  G --> U["Usage by consumer and version"]
  U -->|"informs deprecation"| D
```

## 8. Advantages and disadvantages

**Advantages**

- Consistent experience for consumers
- Fast feedback in pull requests

**Disadvantages**

- Up-front tooling effort
- Rules without an exception process get bypassed

## 9. Design considerations

- Start with five rules people agree on, not fifty.
- Give every rule a rationale and an exception route.
- Classify APIs (public, partner, internal) and vary strictness.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Governance as a meeting | Queues and avoidance; automate the common case |
| No consumer inventory | Nothing can be retired; label traffic by consumer |
| Standards without templates | Compliance costs too much; ship a compliant starter |

## 11. When to use and when not to use

**Good fit**

- Several teams or any external consumers
- Regulated data exposed by API

**Poor fit or caution**

- Heavy process for a single team's internal API

## 12. Related practical labs

- [Lab 08 – API Versioning](../../labs/08-api-versioning/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **How do you retire v1 when partners still use it?**<br/>Measure usage per consumer, announce with `Deprecation` and `Sunset` headers, contact holdouts, brown-out tests, then remove.
2. **What do you automate first?**<br/>Breaking-change detection and mandatory route metadata.
3. **How do you handle exceptions?**<br/>Time-boxed, recorded as an ADR, with an owner.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
