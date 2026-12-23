# Module 10 – The Java Platform at Scale

What happens inside one Java service when load grows: how the JVM uses memory and CPU, how threads wait, when a reactive stack is worth its cost, what a Spring Boot service needs before it takes production traffic, and how to find the real bottleneck instead of guessing.

This module is **notes only**: each topic has a `README.md` with the concept, Mermaid diagrams, worked scenarios, trade-offs, anti-patterns, short Java / Spring snippets, a design checklist and interview questions. There is no Maven build here, but the topics link to runnable code in earlier modules. GitHub, GitLab and IntelliJ render the Mermaid diagrams directly.

| # | Topic | What you'll be able to do |
|---|---|---|
| 1 | [JVM Internals and GC](jvm-internals-and-gc) | Budget container memory, choose a collector, read GC symptoms |
| 2 | [Concurrency and Virtual Threads](concurrency-and-virtual-threads) | Choose a threading model, protect dependencies, avoid pinning |
| 3 | [Reactive Programming with WebFlux](reactive-programming-webflux) | Explain backpressure, keep the event loop free, decide if reactive is justified |
| 4 | [Spring Boot Production Readiness](spring-boot-production-readiness) | Design probes, shutdown, limits and Actuator exposure |
| 5 | [Performance Tuning and Profiling](performance-tuning-and-profiling) | Find a bottleneck with evidence, using JFR and load tests |

**Suggested order:** 1 → 2 → 3 → 4 → 5. If you have a production problem right now, start with 5.

## Where each topic applies

```mermaid
flowchart LR
    LB["Load balancer"] -->|"readiness probe<br/>decides routing"| WEB
    subgraph Pod["Container: CPU and memory limits"]
        subgraph JVM["JVM"]
            WEB["Web server<br/>Tomcat or Netty"] --> TH["Threads<br/>platform, virtual, event loop"]
            TH --> HEAP["Heap<br/>managed by the GC"]
            TH --> POOL["Connection pools"]
            JFR["JFR and Actuator<br/>evidence"] -.-> TH
            JFR -.-> HEAP
        end
    end
    POOL --> DB[("Database")]
    POOL --> SVC["Other services"]
```

## Which topic for which symptom?

| Symptom | Start with |
|---|---|
| Pod restarts with `OOMKilled`, no Java error in the log | [Container memory budget](jvm-internals-and-gc#4-scenario-the-container-memory-budget) |
| p99 spikes that line up with GC pauses | [Choosing a collector](jvm-internals-and-gc#5-scenario-choosing-a-collector) |
| All 200 Tomcat threads busy, CPU at 10 % | [Virtual threads](concurrency-and-virtual-threads) |
| Database overwhelmed after enabling virtual threads | [Limit the dependency, not the threads](concurrency-and-virtual-threads#5-scenario-the-limit-you-did-not-know-you-had) |
| WebFlux service freezes under moderate load | [Blocked event loop](reactive-programming-webflux#4-scenario-the-blocked-event-loop) |
| 502s during every deployment | [Graceful shutdown](spring-boot-production-readiness#5-scenario-zero-downtime-shutdown) |
| A database blip restarts every pod | [Liveness vs readiness](spring-boot-production-readiness#4-scenario-liveness-vs-readiness) |
| "It is slow" and nobody knows why | [The tuning loop](performance-tuning-and-profiling#3-the-tuning-loop) |

## Choosing a concurrency model

```mermaid
flowchart TB
    Q1{"Mostly waiting on I/O?"} -->|"no, CPU-bound"| CPU["Bounded platform pool<br/>about one thread per core"]
    Q1 -->|yes| Q2{"Streaming to many clients,<br/>or need backpressure<br/>end to end?"}
    Q2 -->|yes| Q3{"Drivers non-blocking and<br/>team knows Reactor?"}
    Q3 -->|yes| RX["WebFlux"]
    Q3 -->|no| VT
    Q2 -->|no| VT["Spring MVC + virtual threads<br/>+ explicit concurrency limits"]
```

Four rules hold throughout: **measure before you tune**, **bound every pool and queue**, **the heap is only part of the memory**, and **making threads cheap does not make dependencies faster**.

## Versions used in these notes

| Component | Version | How it was checked |
|---|---|---|
| JVM flags and defaults | JDK 21, 25 and 26 | `-XX:+PrintFlagsFinal` |
| Spring settings | Spring Boot 4.2.1 | Configuration metadata in the released jars |
| Measurements | 12-CPU Windows laptop | Small one-off runs. They show the shape of an effect, not a benchmark |

Defaults change between releases, so check yours with the same tools.

## Related modules

- [Latency vs Throughput](../01-fundamentals/latency-vs-throughput) and [Scalability](../01-fundamentals/scalability): Little's Law, percentiles, scaling laws
- [JPA / Hibernate Performance](../05-databases/jpa-hibernate-performance): often the real bottleneck
- [Retry, Timeout and Bulkhead](../09-microservices-patterns/retry-timeout-bulkhead) and [Circuit Breaker](../09-microservices-patterns/circuit-breaker-resilience4j): surviving slow dependencies
- [Observability](../12-observability), [Docker](../13-cloud-and-devops/docker) and [Kubernetes](../13-cloud-and-devops/kubernetes): running and watching the service
