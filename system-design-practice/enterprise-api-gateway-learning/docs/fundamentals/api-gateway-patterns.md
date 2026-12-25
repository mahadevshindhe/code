# API Gateway Patterns

## 1. What is the concept?

Recurring gateway topologies: **gateway routing**, **gateway offloading**, **gateway aggregation**, **Backend for Frontend (BFF)**, **strangler fig**, and **gateway per domain**.

## 2. Why is it required?

"Use a gateway" is not a design. The pattern determines who owns the gateway, how often it changes and what happens when it fails.

## 3. Business problem it solves

Matching the pattern to the organisation avoids release queues. The strangler fig also lets a business replace a legacy system in slices rather than through a high-risk cutover.

## 4. Architecture and design

| Pattern | Intent | Owner | Main risk |
|---|---|---|---|
| Routing | One entry point, many services | Platform | Route sprawl |
| Offloading | TLS, authentication, quotas at edge | Platform and security | Over-trust in the edge |
| Aggregation | One call replaces several | Product team | Business logic in the edge |
| BFF | Client-specific API | Frontend team | Duplicated logic across BFFs |
| Strangler fig | Gradual migration | Migration team | Never finishing |
| Per domain | Autonomy per bounded context | Domain team | Inconsistent policy |

## 5. How it works internally

Routing and offloading are stateless per request. Aggregation is different: the component fans out, waits, merges and needs a partial-failure policy. That makes it an application, so implement it as a BFF service behind the gateway rather than as a gateway filter.

Strangler fig works by route specificity: `/api/orders/**` goes to the new service while `/api/**` still falls through to the monolith.

## 6. Real-world enterprise example

A lender migrated loan origination from a monolith. Quotes moved first via one gateway route, with 5% of traffic, then all of it. The mobile team owned a BFF that merged quotes with customer data; the platform gateway knew nothing about loans.

## 7. Architecture diagram

```mermaid
flowchart LR
  M["Mobile"] --> G["Edge gateway<br/>routing and offloading"]
  W["Web"] --> G
  G --> MB["Mobile BFF<br/>aggregation"]
  G --> WB["Web BFF"]
  MB --> S1["Quote service"]
  MB --> S2["Customer service"]
  WB --> S1
  G -->|"not yet migrated"| L["Legacy monolith"]
```

## 8. Advantages and disadvantages

**Advantages**

- Shared vocabulary for design reviews
- Patterns compose: edge routing plus BFF is common

**Disadvantages**

- Each extra tier adds latency and deployment units
- BFFs multiply when owned by nobody

## 9. Design considerations

- Assign one owner per gateway or BFF before building it.
- Set a removal date for strangler routes and track remaining legacy traffic.
- Define partial-failure behaviour for aggregation: which fields may be missing?

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Aggregation in gateway filters | Blocks or complicates the event loop; move to a BFF |
| One BFF for all clients | That is a general API with a new name; split or remove it |
| Permanent strangler | Two systems to run forever; plan the legacy shutdown |

## 11. When to use and when not to use

**Good fit**

- Strangler fig for incremental legacy replacement
- BFF when client needs genuinely diverge

**Poor fit or caution**

- No BFF for a single client type
- No per-domain gateways before policy is automated

## 12. Related practical labs

- [Lab 01 – Spring Cloud Gateway](../../labs/01-spring-cloud-gateway/README.md)
- [Lab 09 – Canary and Blue-Green](../../labs/09-canary-and-blue-green/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **Where would you put response aggregation?**<br/>In a BFF, since it needs product ownership, partial-failure logic and its own release cycle.
2. **How do you migrate a monolith without downtime?**<br/>Specific routes to new services, shadow or canary traffic, data synchronisation, then legacy removal.
3. **What is the risk of gateway per domain?**<br/>Policy drift; mitigate with shared templates and automated conformance tests.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
