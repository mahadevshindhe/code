# Spring Cloud Gateway vs Kong

**Short answer**: Spring Cloud Gateway is a framework for a gateway that a Java team *develops*. Kong is a product that a platform team *operates*. The ownership question usually decides.

```mermaid
flowchart LR
  subgraph SCG["Spring Cloud Gateway"]
    J["Java code + YAML"] --> CI["Build and release"] --> A["Gateway application"]
  end
  subgraph K["Kong"]
    Y["Declarative file"] --> V["Validate"] --> N["Running Kong nodes"]
  end
```

## Comparison

| Question | Spring Cloud Gateway | Kong OSS |
|---|---|---|
| Who changes a route? | Developers through a release or configuration service | Platform or API team through configuration |
| How is special logic added? | Java filter | Existing plugin, otherwise Lua, Go, Python or JavaScript |
| How are merchants onboarded? | Develop it, or use Keycloak clients | Consumer with credential |
| How is OIDC solved? | Spring Security | Enterprise plugin, or `jwt` with fixed keys |
| How is it tested? | JUnit, Testcontainers | Configuration validation and API tests |
| Typical mistake | Blocking code, business logic in filters | Unprotected Admin API, plugin sprawl |
| Runtime | JVM: warm-up and memory | Nginx with LuaJIT: low memory use |

## Choose Spring Cloud Gateway when

- one Java team is responsible for edge and services;
- edge logic is specific, such as a proprietary token format;
- the number of routes and consumers is manageable.

## Choose Kong when

- many teams in several languages publish APIs;
- API consumers need their own keys and quotas;
- standard plugins cover the requirements;
- the path to the Enterprise edition is acceptable or an OSS patch strategy exists.

## Combination

Kong at the edge for partners and Spring Cloud Gateway as a domain gateway can make sense. The price is two hops and two skill sets. Justify it as described in [Multi-gateway architecture](../docs/architecture/multi-gateway-architecture.md).

## Migration

| Direction | Main effort |
|---|---|
| Spring → Kong | Custom filters; different route precedence |
| Kong → Spring | Rebuild consumer management and plugin behaviour |

In both directions, write contract tests against the external URL first. They then verify both gateways.

**Labs**: [Lab 01](../labs/01-spring-cloud-gateway/README.md), [Lab 05](../labs/05-kong-api-gateway/README.md) · **Decision**: [ADR-001](../docs/architecture-decisions/adr-001-gateway-selection.md)
