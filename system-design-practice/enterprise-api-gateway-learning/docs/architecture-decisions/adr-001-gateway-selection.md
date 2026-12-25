# ADR-001: Gateway Selection

- **Status**: Accepted for this repository
- **Date**: 2026-12-24
- **Related**: [Selection matrix](../../comparison/selection-matrix.md), [Gateway comparison](../../comparison/gateway-comparison.md)

## Context

The repository teaches four gateways, but the platform in Lab 13 needs one. Enterprises face the same question under different constraints: team skills, number of consumers, runtime platform, required OSS features and operating capacity. This ADR also answers when no gateway is needed.

```mermaid
flowchart TD
  A{"External consumers, several services,<br/>or mandatory uniform edge policy?"} -->|no| N["No API gateway<br/>reverse proxy or platform load balancer"]
  A -->|yes| B{"Custom edge logic in Java,<br/>owned by a Java team?"}
  B -->|yes| S["Spring Cloud Gateway"]
  B -->|no| C{"API consumers with keys,<br/>quotas and plugins?"}
  C -->|no| T["Traefik Proxy"]
  C -->|yes| D{"Runtime changes and OIDC<br/>needed in open source?"}
  D -->|yes| X["Apache APISIX"]
  D -->|no| K["Kong"]
```

## Options

### Spring Cloud Gateway versus Kong

| Criterion | Spring Cloud Gateway | Kong OSS |
|---|---|---|
| Custom logic | Java, testable with familiar tools | Plugins in Lua, Go, Python, JavaScript |
| Consumer management | Build it yourself | Built in |
| Change process | Application release or external configuration | Declarative configuration |
| Operation | Another Spring application | Separate product with its own skills |
| OSS supply | Active releases | OSS images end at the 3.9 series |

Choose **Spring Cloud Gateway** when a Java team owns the edge and needs specific logic. Choose **Kong** when a platform team serves many teams in several languages and values ready-made plugins, and when the Enterprise edition is an acceptable path.

### APISIX versus Traefik

| Criterion | APISIX | Traefik Proxy OSS |
|---|---|---|
| Strength | API policy and dynamic configuration | Automatic discovery and TLS |
| Consumers and API keys | Yes | Not in Traefik Proxy, according to its feature matrix |
| JWT / OIDC | Plugins in the open-source project | Commercial Hub, or `forwardAuth` |
| Additional component | etcd, except in standalone mode | None |

Choose **APISIX** for API products with consumers, quotas and frequent policy changes. Choose **Traefik** for container platforms where routing should follow deployments.

### No gateway

A gateway is **unnecessary** when:

- one application serves one frontend;
- all consumers are internal and a mesh or platform already provides identity and telemetry;
- communication is mainly asynchronous;
- a managed load balancer already covers TLS, routing and WAF, and no consumer policy is needed.

Signals for introducing one later: the third implementation of the same edge policy, the first external partner, or the first need for quotas per consumer.

## Decision

Use **Spring Cloud Gateway** as the main gateway for Labs 01 to 04 and 08 to 13. The audience consists of Java architects, and its filters make the mechanisms visible. Labs 05 to 07 cover the alternatives with comparable scenarios.

## Consequences

- Positive: one language, straightforward debugging and testing.
- Positive: patterns learned here transfer to other products.
- Negative: consumer management and a developer portal are missing.
- Negative: reactive programming needs experience; blocking calls are a permanent risk.
- Review this decision when more than about ten teams need self-service routes, or external consumers need their own credentials.

## Alternatives considered

- **Kong for everything**: hides the mechanisms and limits the OSS path.
- **Managed cloud gateway**: often the right choice in production, but not reproducible locally.
- **Spring Cloud Gateway Server WebMVC**: attractive with virtual threads. Not chosen, because the labs use WebFlux filters; worth a separate evaluation.
