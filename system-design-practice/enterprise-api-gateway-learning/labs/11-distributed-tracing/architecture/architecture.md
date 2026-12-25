# Architecture: Lab 11 – Distributed Tracing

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
  T -->|"ports 16686, 8080"| E
  E --> I
  T -. "no direct access" .- I
```

Everything outside the entry points is unreachable from the host. This is a network measure and does not replace authentication.

## Decisions

- **Spring Boot starter instead of the Java agent**, for explicit dependencies and Micrometer integration. The agent is an alternative for code you cannot change.
- **Collector between services and Jaeger**, so that sampling, redaction and backend can change without redeployment.
- **100% sampling only in the lab.**

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| Collector down | Spans dropped, requests unaffected |
| Header lost | Two separate traces |
| Clock drift between hosts | Child spans appear shifted |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here during implementation.

## Open points for implementation

- Confirm property names and image behaviour against the pinned versions.
- Replace assumed limits and timeouts by measured values.
- Record deviations from this specification with a reason.
