# ADR-004: Preventing the Gateway from Becoming a Single Point of Failure

- **Status**: Accepted
- **Date**: 2026-12-24
- **Related**: [High availability](../architecture/gateway-high-availability.md), [Lab 12](../../labs/12-gateway-high-availability/README.md)

## Context

All external traffic passes through the gateway. The objective is 99.95% per month, about 22 minutes. Relevant failures are instance, zone, dependency and, most often underestimated, faulty configuration.

## Options

| Option | Protects against | Does not protect against |
|---|---|---|
| One instance with restart | Process crash, with an interruption | Everything else |
| Active-passive | Instance, zone | Untested standby, bad configuration |
| Active-active in one region | Instance, zone | Region, bad configuration |
| Active-active in several regions | Region | High cost, data consistency |
| Separate gateways by traffic class | Mutual interference | Failure within one class |

## Decision

**Active-active in at least two zones**, with these rules:

1. Stateless instances; each zone can carry the full load.
2. Liveness checks only the process; readiness governs traffic.
3. The data plane works without its control plane and with a defined failure mode for every dependency.
4. Configuration is versioned, validated and rolled out **in stages**.
5. Separate gateway deployments for traffic classes with different risk.

```mermaid
flowchart LR
  LB["Redundant load balancer"] --> A["Gateway, zone A"] & B["Gateway, zone B"]
  C["Configuration version n+1"] --> V["Validate"] --> A
  A -->|"healthy for 5 minutes"| B
  A -->|"errors rise"| R["Back to version n"]
```

## Consequences

- Positive: instance and zone failure cause no noticeable outage.
- Positive: updates during working hours.
- Negative: capacity reserve of at least 100% with two zones, 50% with three.
- Negative: staged rollout delays changes; an emergency path must be defined and audited.
- Region failure remains a documented risk with its own recovery plan.

## Alternatives considered

- **Clients call services directly as fallback**: bypasses security and is never tested.
- **DNS failover between gateways**: too slow because of caching; useful only between regions.
- **No gateway**: moves the problem into every service; see [ADR-001](adr-001-gateway-selection.md).
