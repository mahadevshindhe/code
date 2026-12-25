# Architecture: Lab 05 – Kong Gateway OSS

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
  T -->|"ports 8000, 8001"| E
  E --> I
  T -. "no direct access" .- I
```

Everything outside the entry points is unreachable from the host. This is a network measure and does not replace authentication.

## Decisions

- **DB-less mode**: the whole gateway state is one file under review. The trade-off is that each change replaces the full configuration.
- **Kong 3.9.x**: the last OSS series with an official prebuilt image at the time of writing. See [TECHNOLOGY_STACK.md](../../../TECHNOLOGY_STACK.md).
- **Keys rendered at start-up**: `kong.yml` contains placeholders, and `kong/render.sh` replaces them from the environment. The rendered file exists only inside the container.
- **Redis policy** for limits, since `cluster` needs a database and `local` counts per node.

## Failure behaviour

| Failure | Expected behaviour |
|---|---|
| Redis down | `fault_tolerant` decides; the default lets requests pass |
| Bad configuration | Kong refuses to load it |
| Target down | Removed by health checks |

Verify each row by the failure scenarios in the [test cases](../README.md#5-testing), and record deviations here.

## Open points

- Run the stack and the scripts in `tests/`; the behaviour of the container images has not been verified yet.
- Replace assumed limits and timeouts by measured values.
