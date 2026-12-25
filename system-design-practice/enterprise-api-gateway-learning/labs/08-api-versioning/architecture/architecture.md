# Architecture: Lab 08 – API Versioning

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

- **URI versioning as the external standard**, header versioning for comparison.
- **Missing version means oldest supported**, so existing clients never change behaviour silently.
- **Two services first, then an adapter**, to experience the cost of parallel code bases.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| One version fails | The other continues |
| Cache ignores the header | Wrong version served; `Vary` prevents it |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here during implementation.

## Open points for implementation

- Confirm property names and image behaviour against the pinned versions.
- Replace assumed limits and timeouts by measured values.
- Record deviations from this specification with a reason.
