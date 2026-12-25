# Architecture: Lab 01 – Spring Cloud Gateway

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
  T -->|"ports 8080"| E
  E --> I
  T -. "no direct access" .- I
```

Everything outside the entry points is unreachable from the host. This is a network measure and does not replace authentication.

## Decisions

- **WebFlux server variant** rather than the WebMVC variant, because it is the more established one and its filters are used in Labs 03 and 04. The trade-off is a reactive programming model.
- **Static service URLs** through Compose DNS. Discovery is a separate concern, covered in Lab 07.
- **Services use Spring MVC**, since they have no need for reactive code. With Java 21, virtual threads can be enabled.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| One service stops | Only its routes return 503 |
| Slow service | 504 after the response timeout; other routes unaffected |
| Gateway stops | Total outage; addressed in Lab 12 |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here during implementation.

## Open points for implementation

- Confirm property names and image behaviour against the pinned versions.
- Replace assumed limits and timeouts by measured values.
- Record deviations from this specification with a reason.
