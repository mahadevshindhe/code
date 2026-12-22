# Module 09 – Microservices Patterns

The patterns that make a system of services work in practice: where to cut it (decomposition), how clients enter (gateway and BFF), how services talk (mesh), how they survive each other's failures (circuit breaker, retry, timeout, bulkhead, rate limiting), how they are configured, and how to get there from an existing system (strangler fig).

This module is **notes only**: each topic has a `README.md` with the concept, Mermaid diagrams, worked scenarios, trade-offs, anti-patterns, short Java / Spring snippets, a design checklist and interview questions. There is no Maven build here. GitHub, GitLab and IntelliJ render the Mermaid diagrams directly.

| # | Topic | What you'll be able to do |
|---|---|---|
| 1 | [Service Decomposition](service-decomposition) | Find service boundaries, test them on paper, split shared data |
| 2 | [API Gateway and BFF](api-gateway-and-bff) | Decide what belongs at the edge, aggregate for clients, keep business logic out |
| 3 | [Service Mesh](service-mesh) | Explain sidecar vs ambient, use mTLS and canaries, judge whether you need a mesh |
| 4 | [Circuit Breaker with Resilience4j](circuit-breaker-resilience4j) | Stop cascading failures, tune thresholds, choose honest fallbacks |
| 5 | [Retry, Timeout and Bulkhead](retry-timeout-bulkhead) | Set timeouts from data, retry without causing storms, isolate dependencies |
| 6 | [Rate Limiting](rate-limiting) | Choose an algorithm and key, enforce limits across instances |
| 7 | [Centralized Configuration](centralized-configuration) | Externalise config safely, separate secrets and flags, roll out changes gradually |
| 8 | [Strangler Fig Migration](strangler-fig-migration) | Replace a legacy system step by step, including its data |

**Suggested order:** 1 → 2 → 5 → 4 → 6 → 7 → 3 → 8. Learn timeouts and retries before circuit breakers, which depend on them. Leave the mesh until you know which problems it would take over.

## How the patterns fit together

```mermaid
flowchart LR
    U["Clients"] --> GW["API gateway<br/>auth, rate limits, routing"]
    GW --> BFF["BFF<br/>aggregation"]
    GW -.->|"not migrated yet"| MONO["Monolith<br/>strangler fig"]
    subgraph Mesh["Service mesh (optional): mTLS, traffic control, telemetry"]
        BFF --> O["Orders"]
        O -->|"timeout, retry, breaker,<br/>bulkhead"| P["Pricing"]
        O --> ODB[("orders DB")]
        P --> PDB[("pricing DB")]
    end
    CFG["Central config"] -.-> Mesh
    CFG -.-> GW
```

## Which pattern for which problem?

| Symptom | Start with |
|---|---|
| Every feature needs changes in three services | [Decomposition](service-decomposition): the boundary is wrong |
| The mobile app makes 12 calls per screen | [BFF](api-gateway-and-bff) |
| Threads are exhausted by one slow dependency | [Timeout, then bulkhead](retry-timeout-bulkhead) |
| A dependency is down and callers keep hitting it | [Circuit breaker](circuit-breaker-resilience4j) |
| Occasional connection resets | [Retry with jitter](retry-timeout-bulkhead), if idempotent |
| One client uses most of the capacity | [Rate limiting](rate-limiting) |
| Internal traffic must be encrypted and authenticated | [Service mesh](service-mesh) |
| Changing a timeout needs a rebuild | [Centralized configuration](centralized-configuration) |
| The monolith blocks every team | [Strangler fig](strangler-fig-migration) |

## The resilience patterns side by side

| Pattern | Limits | Reacts to | Without it |
|---|---|---|---|
| Timeout | Time per call | Slowness | Threads wait forever |
| Retry | Attempts | Transient failure | Users see every brief fault |
| Circuit breaker | Calls to a failing dependency | Failure and slow-call rate | Cascading failure |
| Bulkhead | Concurrent calls | Concurrency | One dependency takes everything |
| Rate limiter | Calls per period | Request volume | One client starves the others |

```mermaid
flowchart LR
    IN["Incoming request"] --> RL["Rate limiter<br/>is this client within its limit?"]
    RL --> S["Service"]
    S --> R["Retry"] --> CB["Circuit breaker"] --> T["Timeout"] --> B["Bulkhead"] --> D["Dependency"]
```

The rate limiter here protects the service from its **callers**. The others protect it from its **dependencies**.

Three rules hold throughout: **every remote call has a timeout**, **retry in only one layer and only what is idempotent**, and **keep business rules in services, not in gateways, proxies or meshes**.

## Related modules

- [Microservices](../08-architecture-styles/microservices) and [Domain-Driven Design](../08-architecture-styles/domain-driven-design): whether to split, and how to model the parts
- [Service Discovery](../03-load-balancing-and-proxies/service-discovery) and [Reverse Proxy](../03-load-balancing-and-proxies/reverse-proxy): how requests find an instance
- [Saga Pattern](../07-distributed-systems/saga-pattern), [Idempotency](../07-distributed-systems/idempotency) and [Transactional Outbox](../06-messaging-and-streaming/transactional-outbox): consistency across services
- [Observability](../12-observability) and [Deployment Strategies](../13-cloud-and-devops/deployment-strategies): seeing and releasing safely
