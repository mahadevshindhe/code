# ADR-003: Rate Limiting Strategy

- **Status**: Accepted
- **Date**: 2026-12-24
- **Related**: [Rate limiting](../resilience/rate-limiting.md), [Lab 03](../../labs/03-redis-rate-limiting/README.md)

## Context

Quotas must hold per consumer across several gateway instances. The limiter lies in the path of every request, so its latency and failures affect everything.

## Options

| Option | Accuracy | Latency | Dependency |
|---|---|---|---|
| Counter in each instance | Limit × instances | None | None |
| Counter in each instance, limit ÷ instances | Approximate; wrong when scaling or with uneven load | None | None |
| Shared counter in Redis | Exact for practical purposes | One network round trip | Redis |
| Local counter with periodic synchronisation | Approximate, bounded error | Very low | Redis, not per request |

**Redis is appropriate** when several instances share contractual or security-relevant quotas and a round trip of about a millisecond is acceptable.

**Redis is not necessary** when there is one instance, when the limit only gives rough overload protection (use local limits), or when a CDN or managed gateway already enforces the quota.

## Decision

Use a **token bucket in Redis** with an atomic script, keyed by authenticated client and route group. Add a coarse local or upstream limit per IP before authentication.

```mermaid
flowchart TD
  Q["Quota check"] --> R{"Redis answers within 100 ms?"}
  R -->|yes| T{"Token available?"}
  T -->|yes| F["Forward"]
  T -->|no| X["429 + Retry-After"]
  R -->|no| E{"Endpoint class"}
  E -->|"ordinary"| O["Fail open + alert"]
  E -->|"login, export, abuse-critical"| C["Fail closed, 503"]
```

## Consequences

- Positive: quotas remain correct when gateways scale.
- Positive: bursts are allowed in a controlled way.
- Negative: Redis becomes a critical component that needs replication and monitoring.
- Negative: fail open means that quotas do not apply during a Redis outage. Service bulkheads limit the effect.
- The built-in Spring filter always fails open; the closed variant requires our own implementation.

## Alternatives considered

- **Bucket4j**: supported by Spring Cloud Gateway and offers several stores. Reasonable if Redis is unavailable.
- **Limits in the services**: suitable for business limits such as "five payments per hour", but too late for overload protection.
- **Fixed window**: simpler, but allows up to twice the limit at window boundaries.
