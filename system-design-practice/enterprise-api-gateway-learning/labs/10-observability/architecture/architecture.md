# Architecture: Lab 10 – Observability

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
  T -->|"ports 9090, 3000, 8080"| E
  E --> I
  T -. "no direct access" .- I
```

Everything outside the entry points is unreachable from the host. This is a network measure and does not replace authentication.

## Decisions

- **Pull with Prometheus** instead of pushing metrics over OTLP: simple and transparent for learning.
- **Separate management port 9000**, so that no route can expose actuator.
- **Logs to stdout only**; a log store would add much weight and is an improvement item.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| Prometheus down | Gap in metrics, traffic unaffected |
| Grafana down | Alerts in Prometheus continue |
| High load | Metrics stay constant in cost; log volume grows |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here during implementation.

## Open points for implementation

- Confirm property names and image behaviour against the pinned versions.
- Replace assumed limits and timeouts by measured values.
- Record deviations from this specification with a reason.
