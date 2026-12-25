# Architecture: Lab 03 – Redis Rate Limiting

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

- **Token bucket in Redis**, see [ADR-003](../../../docs/architecture-decisions/adr-003-rate-limiting-strategy.md).
- **Short Redis command timeout** (about 100 ms), so that a slow Redis cannot stall all traffic.
- **WireMock as backend**, since backend logic is irrelevant here.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| Redis down | Open for quotes, closed for exports |
| Redis slow | Command timeout, then the same policy |
| Redis restarted without persistence | Buckets start full; acceptable |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here during implementation.

## Open points for implementation

- Confirm property names and image behaviour against the pinned versions.
- Replace assumed limits and timeouts by measured values.
- Record deviations from this specification with a reason.
