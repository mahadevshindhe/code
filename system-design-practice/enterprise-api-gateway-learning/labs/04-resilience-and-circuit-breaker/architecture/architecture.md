# Architecture: Lab 04 – Resilience and Circuit Breaker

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
  T -->|"ports 8090, 8080"| E
  E --> I
  T -. "no direct access" .- I
```

Everything outside the entry points is unreachable from the host. This is a network measure and does not replace authentication.

## Decisions

- **Breaker outside retry**, so it records the final result and an open breaker prevents retries.
- **No retry for payments** at the gateway; clients retry with an idempotency key.
- **Semaphore bulkhead with zero wait**, which suits event loops. Spring Cloud CircuitBreaker provides it for reactive pipelines through `ReactiveResilience4jBulkheadProvider` when `resilience4j-bulkhead` is on the classpath.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| Hard error | Fast fallback after the breaker opens |
| Slow response | Timeout, then slow-call detection |
| Flapping service | Repeated half-open cycles; alert on frequency |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here during implementation.

## Open points for implementation

- Confirm property names and image behaviour against the pinned versions.
- Replace assumed limits and timeouts by measured values.
- Record deviations from this specification with a reason.
