# Architecture: Lab 07 – Traefik Proxy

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
  T -->|"ports 8088, 8443, 8089"| E
  E --> I
  T -. "no direct access" .- I
```

Everything outside the entry points is unreachable from the host. This is a network measure and does not replace authentication.

## Decisions

- **Docker provider with opt-in**: convenience without accidental exposure.
- **Local certificate instead of ACME**, because Let's Encrypt cannot reach a laptop.
- **No JWT validation here**: Traefik's feature matrix lists JWT and OIDC under the commercial Hub. `forwardAuth` is the OSS route.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| Replica stops | Removed on the Docker event |
| Docker API unavailable | Last known configuration is kept |
| Traefik stops | All routes unavailable |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here during implementation.

## Open points for implementation

- Confirm property names and image behaviour against the pinned versions.
- Replace assumed limits and timeouts by measured values.
- Record deviations from this specification with a reason.
