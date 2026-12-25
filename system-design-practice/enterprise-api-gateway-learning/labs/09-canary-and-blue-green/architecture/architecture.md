# Architecture: Lab 09 – Canary and Blue-Green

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
  T -->|"ports 9090, 8080"| E
  E --> I
  T -. "no direct access" .- I
```

Everything outside the entry points is unreachable from the host. This is a network measure and does not replace authentication.

## Decisions

- **Gateway weights rather than replica counts**, giving exact percentages independent of instance numbers.
- **Concurrent baseline**, so daily variation affects both versions.
- **Weight update through an actuator endpoint** (`/actuator/canary`) on the private management port, protected by a password and logged. The weight is held in the memory of one gateway; several instances need a shared store.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| Canary fails | Weight 0 |
| Script fails midway | The script sets the weight to 0 before it ends. If it is killed (`SIGKILL`), the weight stays |
| Gateways disagree on weight | Brief deviation; verify convergence |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here.

## Open points

- Run the stack and the scripts in `tests/`; the behaviour of the container images has not been verified yet.
- Replace assumed limits and timeouts by measured values.
