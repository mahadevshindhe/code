# ADR-002: Where Authentication and Authorisation Happen

- **Status**: Accepted
- **Date**: 2026-12-24
- **Related**: [Authentication vs authorisation](../security/authentication-vs-authorization.md), [Lab 02](../../labs/02-keycloak-jwt-security/README.md)

## Context

External requests carry JWTs from Keycloak. We must decide whether the gateway, the services, or both validate them. Internal networks are not assumed to be safe, and object ownership is known only to the services.

## Options

| Option | Advantages | Disadvantages |
|---|---|---|
| A. Gateway only | Simple services, one implementation | Any internal access bypasses security; no object-level check |
| B. Services only | Strong isolation, domain knowledge available | Invalid traffic reaches services; policy can drift |
| C. Both, with divided responsibility | Defence in depth, early rejection | Double validation and configuration |

## Decision

**Option C.** Responsibilities are divided, not duplicated without purpose:

```mermaid
flowchart LR
  R["Request + JWT"] --> G["Gateway<br/>signature, issuer, audience, expiry<br/>coarse role by path"]
  G -->|"original token"| S["Service<br/>validates token again<br/>permission and ownership"]
  X["Internal caller without token"] -->|"rejected"| S
```

1. The gateway authenticates and applies coarse rules by path.
2. The gateway removes inbound identity headers and forwards the original token.
3. Each service validates the token and decides on functions, objects and fields.
4. Both deny by default.

## Consequences

- Positive: a gateway configuration error alone does not expose data.
- Positive: services can be tested and operated independently of the gateway.
- Negative: signature validation happens twice; the CPU cost is small, but must be measured.
- Negative: issuer, audience and key rotation need consistent configuration, so provide a shared starter or template.
- Tokens forwarded to several services widen their exposure. For sensitive flows, introduce token exchange.

## Alternatives considered

- **Signed internal token issued by the gateway**: reduces dependency on external token formats, but makes the gateway an issuer with its own key management.
- **mTLS only, internally**: proves which service is calling, not on whose behalf. Complementary, not sufficient.
- **Central policy engine**: useful for complex rules. Data for ownership decisions still comes from the service.
