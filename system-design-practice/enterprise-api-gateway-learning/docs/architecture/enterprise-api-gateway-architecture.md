# Enterprise API Gateway Architecture

## 1. What is the concept?

The arrangement of edge, gateway, identity, state and observability components that lets many teams publish APIs under common policy without sharing a failure domain or a release train.

## 2. Why is it required?

A single gateway diagram hides the decisions that matter: trust zones, configuration flow, failure behaviour of dependencies, and ownership.

## 3. Business problem it solves

Regulated firms must show who could call what, and when that changed. They also need to publish an API in days. The architecture must satisfy both by making policy automated and reviewable.

## 4. Architecture and design

Design in five layers:

1. **Edge**: DNS, CDN, WAF and DDoS protection. Usually bought.
2. **Gateway data plane**: at least two instances over separate failure zones, stateless.
3. **Policy dependencies**: identity provider and Redis. Each needs a stated failure mode.
4. **Services**: reachable only through the gateway network, and validating tokens themselves.
5. **Control and telemetry**: Git-based configuration, metrics, logs and traces.

| Dependency lost | Recommended behaviour |
|---|---|
| Identity provider | Continue with cached signing keys; new logins fail |
| Redis | Fail open for ordinary quotas, fail closed for abuse-critical endpoints |
| Control plane | Continue on last known configuration |
| Trace backend | Drop spans; never block requests |

## 5. How it works internally

Runtime traffic and configuration are separate flows. A route change is a pull request, linted and tested, then rolled out to one gateway instance or zone before the rest. Request handling uses only local state (routes, cached keys) plus one bounded call to Redis. That property is what makes the tier horizontally scalable.

## 6. Real-world enterprise example

A card issuer runs separate gateway deployments for mobile, partners and internal back office. All use the same configuration templates, so policy is identical, but a partner flood cannot exhaust mobile capacity. Route changes merge after an automated check that every route declares an owner, authentication mode and timeout.

## 7. Architecture diagram

```mermaid
flowchart TB
  C["Clients and partners"] --> E["CDN / WAF"]
  E --> LB["Load balancer"]
  subgraph DMZ["Edge zone"]
    LB --> G1["Gateway A"]
    LB --> G2["Gateway B"]
  end
  subgraph Policy["Policy dependencies"]
    K["Keycloak"]
    R[("Redis")]
  end
  subgraph Core["Service zone"]
    S1["Customer"]
    S2["Order"]
    S3["Payment"]
    DB[("PostgreSQL")]
  end
  G1 & G2 --> S1 & S2 & S3
  S1 & S2 & S3 --> DB
  G1 & G2 -.-> K
  G1 & G2 -.-> R
  Git["Git config"] -->|"CI/CD"| G1 & G2
  G1 & G2 -.->|"OTLP / scrape"| OBS["Prometheus, Grafana, Jaeger"]
```

## 8. Advantages and disadvantages

**Advantages**

- Clear trust zones and failure behaviour
- Teams self-serve inside automated guardrails

**Disadvantages**

- Significant platform investment before the first API benefits
- More components to patch and monitor

## 9. Design considerations

- Write down fail-open or fail-closed for each dependency before go-live.
- Size for the loss of one zone: with two zones, each must carry 100%.
- Agree route metadata: owner, data classification, SLO, authentication mode.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Undefined Redis failure behaviour | The library default decides for you during an incident |
| Same gateway for admin and public APIs | One misconfigured route exposes administration; separate listeners or deployments |
| Telemetry in the request path | Export asynchronously with bounded queues |

## 11. When to use and when not to use

**Good fit**

- Several teams, external consumers, or regulatory evidence requirements
- Traffic classes with different risk

**Poor fit or caution**

- A start-up with one team; begin with one managed gateway
- Purely internal systems on one platform with a mesh

## 12. Related practical labs

- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)
- [Lab 12 – Gateway High Availability](../../labs/12-gateway-high-availability/README.md)
- [Lab 02 – Keycloak and JWT Security](../../labs/02-keycloak-jwt-security/README.md)

## 13. Interview questions

1. **What happens to your platform when Keycloak is down?**<br/>Existing tokens keep validating against cached JWKS until they expire; new logins and refreshes fail.
2. **How do you separate partner and mobile traffic?**<br/>Separate deployments with shared templates, or at least quotas and per-route bulkheads.
3. **How do you evidence access control to an auditor?**<br/>Versioned route policy, automated checks, and access logs linked by correlation ID.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
