# Architecture: Lab 02 – Keycloak and JWT Security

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
  T -->|"ports 8180, 8080"| E
  E --> I
  T -. "no direct access" .- I
```

Everything outside the entry points is unreachable from the host. This is a network measure and does not replace authentication.

## Decisions

- **Validate twice.** See [ADR-002](../../../docs/architecture-decisions/adr-002-centralized-security.md).
- **Relay the original token** rather than identity headers, because it stays verifiable. Token exchange would narrow it further.
- **Local JWT validation** instead of introspection: lower latency, with revocation delayed until expiry.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| Keycloak down | Cached keys keep validating; no new logins |
| Unknown `kid` | One JWKS refresh, then 401 |
| Clock drift | Tokens rejected early or late; synchronise time |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here during implementation.

## Open points for implementation

- Confirm property names and image behaviour against the pinned versions.
- Replace assumed limits and timeouts by measured values.
- Record deviations from this specification with a reason.
