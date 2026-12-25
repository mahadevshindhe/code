# Architecture: Lab 06 – Apache APISIX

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
  T -->|"ports 9080, 9180"| E
  E --> I
  T -. "no direct access" .- I
```

Everything outside the entry points is unreachable from the host. This is a network measure and does not replace authentication.

## Decisions

- **Traditional role with etcd**, since dynamic change is the learning goal. Production separates control plane and data plane.
- **Admin API driven by Git**, to avoid untracked manual changes.
- **One etcd node** is a lab simplification; production needs three or five.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| etcd down | Data plane serves its in-memory configuration |
| etcd down and APISIX restarted | No configuration available; plan for it |
| Redis down | `allow_degradation` decides between open and closed |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here during implementation.

## Open points for implementation

- Confirm property names and image behaviour against the pinned versions.
- Replace assumed limits and timeouts by measured values.
- Record deviations from this specification with a reason.
