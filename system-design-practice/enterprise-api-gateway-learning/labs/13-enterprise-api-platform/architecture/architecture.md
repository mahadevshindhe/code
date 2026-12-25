# Architecture: Lab 13 – Enterprise API Platform

This document records decisions and failure behaviour. Component and sequence diagrams are in the [lab README](../README.md#2-architecture).

## Trust boundaries

```mermaid
flowchart LR
  subgraph HOST["Host, bound to 127.0.0.1"]
    T["Client and tools"]
  end
  subgraph NET["Compose network: backend"]
    E["Published entry points"]
    I["Unpublished services and stores"]
  end
  T -->|"ports 8180, 9090, 3000, 16686, 8080"| E
  E --> I
  T -. "no direct access" .- I
```

Everything outside the entry points is unreachable from the host. This is a network measure and does not replace authentication.

## Decisions

- **Spring Cloud Gateway as platform gateway**, since the team is a Java team; see [ADR-001](../../../docs/architecture-decisions/adr-001-gateway-selection.md).
- **Database per service** on one PostgreSQL server in the lab; separate instances in production.
- **Synchronous payment with reconciliation** rather than messaging, which keeps the scope on the gateway.
- **One gateway instance by default** because of memory; Lab 12's topology applies in production.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| Provider | 202 with status PENDING after the 2 s timeout; reconciled later. A breaker around the provider is a useful extension |
| Redis | Fail open with alert |
| Keycloak | Existing tokens valid until expiry |
| PostgreSQL | Affected services 503; gateway remains available |
| Telemetry | No effect on requests |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here.

## Open points

- Run the stack and the scripts in `tests/`; the behaviour of the container images has not been verified yet.
- Replace assumed limits and timeouts by measured values.
