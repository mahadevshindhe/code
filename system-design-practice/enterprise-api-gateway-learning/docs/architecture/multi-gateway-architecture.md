# Multi-Gateway Architecture

## 1. What is the concept?

Running more than one gateway deployment, or more than one product, with an explicit division of responsibility.

## 2. Why is it required?

One gateway rarely fits partners, mobile, internal admin and several regions. Acquisitions also bring products you did not choose.

## 3. Business problem it solves

It limits blast radius, meets data-residency rules, and lets domains move independently while the enterprise keeps common policy.

## 4. Architecture and design

| Topology | Split by | Suits | Cost |
|---|---|---|---|
| Two-tier | Edge, then domain gateways | Large organisations | Extra hop and double policy |
| Per traffic class | Partner, mobile, internal | Risk isolation | More deployments |
| Per region | Geography | Residency, latency | Config replication |
| Mixed products | Need or history | Transition periods | Two skill sets |

In a two-tier design the edge owns TLS, WAF, coarse authentication and global quotas. Domain gateways own routing, fine-grained limits and versioning.

## 5. How it works internally

Each tier must know what the previous one guaranteed. Pass identity as a signed token, not as a plain `X-User` header, and strip inbound identity headers at the outermost tier. Correlation uses the same `traceparent`, so both hops appear in a single trace. Deadlines must shrink at each tier.

## 6. Real-world enterprise example

An insurer kept Kong for brokers after an acquisition and used Spring Cloud Gateway for its Java digital platform. A shared policy document and one conformance suite ran against both. Convergence was later rejected because the suite had made the difference harmless.

## 7. Architecture diagram

```mermaid
flowchart TB
  P["Partners"] --> PG["Partner gateway<br/>Kong"]
  M["Mobile and web"] --> EG["Digital edge gateway"]
  EG --> DG1["Payments domain gateway"]
  EG --> DG2["Lending domain gateway"]
  PG --> DG1
  DG1 --> S1["Payment services"]
  DG2 --> S2["Loan services"]
  POL["Shared policy and conformance tests"] -.-> PG & EG & DG1 & DG2
```

## 8. Advantages and disadvantages

**Advantages**

- Smaller failure and change domains
- Fits organisational boundaries

**Disadvantages**

- More latency, more cost, harder debugging
- Policy drift without automation

## 9. Design considerations

- Require a named reason (risk, residency, ownership) for every additional gateway.
- Test the same policy conformance suite against every gateway.
- Define which tier returns 401, 403 and 429, to keep errors predictable.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Both tiers rate limit the same key | Confusing 429s; split global and domain limits |
| Plain identity headers between tiers | Spoofable; use signed tokens or mTLS-bound identity |
| Different error formats per gateway | Standardise on RFC 9457 problem details |

## 11. When to use and when not to use

**Good fit**

- Distinct risk classes or regulatory regions
- Domains with separate platform teams

**Poor fit or caution**

- One team, one region, one consumer group
- As a workaround for poor quota configuration

## 12. Related practical labs

- [Lab 05 – Kong Gateway OSS](../../labs/05-kong-api-gateway/README.md)
- [Lab 06 – Apache APISIX](../../labs/06-apisix-api-gateway/README.md)
- [Lab 07 – Traefik Proxy](../../labs/07-traefik-api-gateway/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **When is a second gateway justified?**<br/>When isolation, residency or ownership demands it and quotas cannot deliver it.
2. **How do you prevent policy drift?**<br/>One policy specification, shared templates, one conformance suite in CI.
3. **How does identity cross tiers?**<br/>As a validated token, with inbound identity headers stripped at the edge.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
