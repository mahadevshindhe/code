# Module 12 – Observability

How to know what a running system is doing, and to answer questions nobody thought of in advance: what happened (logs), how much and how often (metrics), where the time went across services (traces), and whether users are affected enough to wake someone up (SLOs and alerting).

This module is **notes only**: each topic has a `README.md` with the concept, Mermaid diagrams, worked scenarios, trade-offs, anti-patterns, short Java / Spring snippets, a design checklist and interview questions. There is no Maven build here, but the topics link to runnable code in earlier modules. GitHub, GitLab and IntelliJ render the Mermaid diagrams directly.

| # | Topic | What you'll be able to do |
|---|---|---|
| 1 | [Structured Logging](structured-logging) | Produce searchable logs, correlate them, keep secrets and cost out |
| 2 | [Metrics with Micrometer and Prometheus](metrics-micrometer-prometheus) | Choose metric types, control cardinality, compute correct percentiles |
| 3 | [Distributed Tracing with OpenTelemetry](distributed-tracing-opentelemetry) | Follow a request across services, find broken propagation, sample sensibly |
| 4 | [SLOs, SLIs and Alerting](slo-sli-and-alerting) | Define reliability with numbers and alert on what users feel |

**Suggested order:** 1 → 2 → 3 → 4. If your team suffers from too many alerts, start with 4.

## The three signals

| Signal | Answers | Cost grows with | Weak at |
|---|---|---|---|
| **Metrics** | Is something wrong? Since when? How much? | Number of label combinations | Explaining a single request |
| **Traces** | Where in the system? | Requests × spans | Trends over months |
| **Logs** | Why exactly? | Requests × lines | Totals and trends |

```mermaid
flowchart LR
    A["Alert<br/>error budget burning"] --> M["Metrics<br/>checkout, since 14:05"]
    M -->|"exemplar"| T["Trace<br/>payment call takes 4 s"]
    T -->|"trace ID"| L["Logs<br/>connection pool exhausted"]
    L --> F["Cause found"]
```

The links between the signals make the difference: the same **trace ID** in logs and traces, the same service name everywhere, and exemplars that lead from a chart to an example request.

## A typical architecture

```mermaid
flowchart LR
    subgraph App["Spring Boot service"]
        OBS["Observation API"] --> MM["Micrometer metrics"]
        OBS --> TR["Tracing bridge"]
        LOG["Logback, JSON"]
    end
    MM -->|"scraped"| PROM[("Prometheus")]
    TR -->|"OTLP"| COL["OpenTelemetry<br/>Collector"]
    LOG -->|"stdout, node agent"| COL
    COL --> TS[("Trace store<br/>Tempo, Jaeger")]
    COL --> LS[("Log store<br/>Loki, Elasticsearch")]
    PROM --> G["Grafana"]
    TS --> G
    LS --> G
    PROM --> AM["Alertmanager"] --> P["On-call person"]
```

The **Collector** separates services from vendors: filtering, sampling, masking and routing change in one place, without redeploying 40 services.

## Which topic for which question?

| Question | Start with |
|---|---|
| Our logs cannot be searched for an order | [Structured Logging](structured-logging) |
| A trace stops in the middle | [The broken trace](distributed-tracing-opentelemetry#4-scenario-the-broken-trace) |
| Prometheus runs out of memory | [Cardinality](metrics-micrometer-prometheus#5-scenario-the-label-that-killed-prometheus) |
| p99 on the dashboard does not match what users say | [Percentiles](metrics-micrometer-prometheus#6-scenario-percentiles-that-lie) |
| We get 200 alerts per week and ignore them | [Alert on symptoms](slo-sli-and-alerting#6-scenario-from-200-alerts-to-5) |
| May we release today? | [Error budgets](slo-sli-and-alerting#4-the-error-budget) |
| The observability bill is higher than the hosting bill | [Log volume](structured-logging#7-scenario-the-log-bill), [sampling](distributed-tracing-opentelemetry#6-scenario-what-to-keep) |

Four rules hold throughout: **instrument once, through one API**, **one trace ID in every signal**, **alert on symptoms and diagnose with causes**, and **every signal has an owner and a retention period**.

## Versions used in these notes

Outputs marked as "from a test" come from a small **Spring Boot 4.2.0** application on Java 25. Alert rules were checked and unit tested with `promtool` 3.17. Property names were compared with the Boot 4.2 configuration metadata.

## Related modules

- [Latency vs Throughput](../01-fundamentals/latency-vs-throughput) and [Availability and Reliability](../01-fundamentals/availability-and-reliability): percentiles, nines, error budgets
- [Performance Tuning and Profiling](../10-java-platform-at-scale/performance-tuning-and-profiling): from "which service" to "which method"
- [Spring Boot Production Readiness](../10-java-platform-at-scale/spring-boot-production-readiness): Actuator and health checks
- [OWASP Top 10](../11-security/owasp-top-10): security events and alerting
