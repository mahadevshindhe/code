# Architecture Overview

How the labs fit together, and which conventions they share.

## Target picture

```mermaid
flowchart TB
  CL["App, web, merchants"] --> LB["Load balancer, Lab 12"]
  LB --> GW["API gateway<br/>routing: Labs 01, 05, 06, 07<br/>versions and rollout: Labs 08, 09"]
  GW --> SV["Business services"]
  GW -.->|"token validation, Lab 02"| KC["Keycloak"]
  GW -.->|"quotas, Lab 03"| RD[("Redis")]
  GW -->|"timeouts, breakers, Lab 04"| SV
  SV --> PG[("PostgreSQL")]
  GW & SV -.->|"metrics, Lab 10"| PM["Prometheus, Grafana"]
  GW & SV -.->|"traces, Lab 11"| JG["Collector, Jaeger"]
```

Lab 13 builds this picture as one platform.

## Principles

1. **Uniform edge policy belongs in the gateway; domain rules belong in services.**
2. **Services do not trust the network.** They validate tokens themselves ([ADR-002](docs/architecture-decisions/adr-002-centralized-security.md)).
3. **Gateway instances are stateless.** Shared state lives in Redis ([ADR-003](docs/architecture-decisions/adr-003-rate-limiting-strategy.md)).
4. **Every dependency has a defined failure mode.**
5. **Configuration is versioned** and rolled out in stages ([ADR-004](docs/architecture-decisions/adr-004-gateway-high-availability.md)).

## Lab dependencies

```mermaid
flowchart LR
  L1["01 Gateway"] --> L2["02 Security"] & L3["03 Rate limiting"] & L4["04 Resilience"]
  L1 --> L8["08 Versioning"]
  L1 --> L10["10 Observability"]
  L10 --> L9["09 Canary"]
  L10 --> L11["11 Tracing"]
  L3 --> L12["12 High availability"]
  L2 & L4 & L8 & L11 & L12 --> L13["13 Platform"]
  L5["05 Kong"] ~~~ L6["06 APISIX"] ~~~ L7["07 Traefik"]
```

Labs 05 to 07 are independent. Each lab contains its own copy of what it needs, so it can run alone. The duplication is deliberate.

## Shared conventions

| Topic | Convention |
|---|---|
| External paths | `/api/v{major}/{resource}` |
| Errors | RFC 9457 `application/problem+json` with `correlationId` |
| Correlation | `X-Correlation-Id` for people, W3C `traceparent` for tools |
| Service ports | Gateway 8080, customer 8081, order 8082, payment 8083 |
| Management port | 9000, internal only, from Lab 09 onwards |
| Monetary amounts | Decimal strings with ISO 4217 currency, never floating point |
| Java packages | `com.example.gateway.<service>` |
| Networks | Only entry points and local tools publish ports, bound to `127.0.0.1` |

All ports are listed in [TECHNOLOGY_STACK.md](TECHNOLOGY_STACK.md). Run one lab at a time, because labs reuse the same ports.

## Diagrams

The ten core diagrams are collected in [reference-architectures/diagrams](reference-architectures/diagrams/README.md).
