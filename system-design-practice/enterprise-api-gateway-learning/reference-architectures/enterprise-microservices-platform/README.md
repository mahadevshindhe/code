# Reference Architecture: Enterprise Microservices Platform

For organisations with many teams, existing systems and several runtime environments. The main problem here is **coordination**, not load.

## Starting point

- 25 teams, about 180 services in Java, .NET and Node.js
- Kubernetes for new services, virtual machines for older ones, a mainframe with fixed capacity
- Internal, partner and public consumers

## Architecture

```mermaid
flowchart TB
  EXT["Public and partners"] --> EG["Edge gateway<br/>platform team"]
  INT["Employees"] --> IG["Internal gateway"]
  EG & IG --> D1["Domain gateway: customer"]
  EG & IG --> D2["Domain gateway: orders"]
  subgraph K8S["Kubernetes with service mesh"]
    D1 --> S1["Customer services"]
    D2 --> S2["Order services"]
    S2 -->|"events"| BUS["Kafka"]
    BUS --> S1
  end
  D2 --> ACL["Anti-corruption layer<br/>200 TPS limit"] --> MF["Mainframe"]
  subgraph PLAT["Platform services"]
    CAT["API catalogue"]
    CI["Policy checks in CI"]
    OBS["Telemetry"]
  end
  CI -.-> EG & IG & D1 & D2
```

## Responsibilities

| Element | Owner | Decides on |
|---|---|---|
| Edge gateway | Platform and security | TLS, WAF, authentication, global quotas |
| Domain gateway | Domain team | Routes, versions, fine-grained limits |
| Service mesh | Platform | mTLS, internal telemetry |
| API catalogue | Architecture | Minimum metadata, standards |
| Service | Product team | Business logic, object authorisation |

## Key decisions

| Decision | Reason | Price |
|---|---|---|
| Two gateway tiers | Team autonomy with common edge protection | Additional hop |
| Rules as code in CI | Boards do not scale to 25 teams | Initial effort for tooling |
| Mesh internally, gateway externally | Different identities and tasks | Two technologies |
| Anti-corruption layer for the mainframe | Protects fixed capacity and hides its model | Own service to maintain |
| Events for data distribution | Fewer synchronous chains | Eventual consistency |

## Introduction in stages

1. Edge gateway and catalogue for new public APIs.
2. Policy checks in CI, initially as warnings.
3. Domain gateways for two pilot domains.
4. Migrate old entry points using the strangler fig pattern.
5. Switch policy checks to mandatory.

Service mesh and domain gateways are only worthwhile when the first stages are stable. With fewer than about ten teams, one well-automated gateway tier is usually enough.

## Risks

| Risk | Countermeasure |
|---|---|
| Domain gateways diverge | Shared templates and conformance tests |
| Platform team becomes the bottleneck | Self-service with automated checks |
| Mainframe overload | Concurrency limit, queue, cached reads |

## Review questions

1. Which decision may a domain team make without asking?
2. How do you find out who uses an API before it is switched off?
3. What justifies the second gateway tier to a cost-conscious CIO?
