# Architecture: Lab 12 – Gateway High Availability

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

- **Active-active** instead of standby, so that every instance is proven continuously. See [ADR-004](../../../docs/architecture-decisions/adr-004-gateway-high-availability.md).
- **Nginx as a stand-in** for a cloud load balancer; itself a single point of failure here.
- **Configuration as a versioned artefact**, deployed in stages.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| Instance | Other instances take over |
| Load balancer | Outage in the lab; redundant in production |
| Docker host | Outage in the lab; separate zones in production |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here during implementation.

## Open points for implementation

- Confirm property names and image behaviour against the pinned versions.
- Replace assumed limits and timeouts by measured values.
- Record deviations from this specification with a reason.
