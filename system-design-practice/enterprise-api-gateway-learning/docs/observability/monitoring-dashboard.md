# Monitoring Dashboards

## 1. What is the concept?

A visual arrangement of metrics that answers a defined operational question, organised so a person on call moves from symptom to cause.

## 2. Why is it required?

Dashboards that show everything answer nothing. During an incident, people need the first useful panel within seconds.

## 3. Business problem it solves

Faster recovery and a shared view of service health for engineering and business.

## 4. Architecture and design

Three levels, each linking to the next:

1. **Overview**: SLO status, total rate, error rate, p95. Is there a problem?
2. **Route**: RED per route, 429 and 401 rates, breaker state. Where is it?
3. **Resource**: pools, event loops, JVM, Redis latency. Why?

## 5. How it works internally

Grafana queries Prometheus on each refresh. Expensive histogram queries over long ranges should be precomputed with recording rules. Dashboards and data sources are provisioned from files, so they are reviewed in Git and identical in each environment.

| Panel | Query sketch |
|---|---|
| Error ratio | `sum(rate(..._count{outcome="SERVER_ERROR"}[5m])) / sum(rate(..._count[5m]))` |
| p95 by route | `histogram_quantile(0.95, sum by (le, routeId)(rate(..._bucket[5m])))` |
| Rate limited | `sum by (routeId)(rate(..._count{httpStatusCode="429"}[5m]))` |

## 6. Real-world enterprise example

An on-call engineer opened an overview showing an 8% error ratio, clicked through to payments with its breaker open, and saw the payment provider's latency at 10 s. Total time to cause: two minutes.

## 7. Architecture diagram

```mermaid
flowchart TD
  A["Alert: error budget burning"] --> O["Overview dashboard"]
  O --> R["Route dashboard: payments"]
  R --> X["Resource dashboard"]
  R --> T["Traces filtered by route"]
  T --> L["Logs by trace ID"]
```

## 8. Advantages and disadvantages

**Advantages**

- Guided path from symptom to cause
- Shared evidence in incidents and reviews

**Disadvantages**

- Dashboards decay without owners
- Someone must still be alerted; nobody watches a wall

## 9. Design considerations

- Put units, thresholds and SLO lines on panels.
- Annotate deployments and configuration changes.
- Remove panels that no incident used in six months.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Dashboard per team with different definitions | Agree on one error-rate definition |
| Manual edits in the UI | Lost on redeploy; provision from Git |
| Colour as the only signal | Add labels and values for accessibility |

## 11. When to use and when not to use

**Good fit**

- On-call triage, release verification and SLO reviews

**Poor fit or caution**

- As the alerting mechanism
- For per-user questions; use logs

## 12. Related practical labs

- [Lab 10 – Observability](../../labs/10-observability/README.md)
- [Lab 12 – Gateway High Availability](../../labs/12-gateway-high-availability/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **What are the four panels on your gateway overview?**<br/>Rate, error ratio against the SLO, p95/p99, and saturation such as pending connections.
2. **How do you link metrics to traces?**<br/>Exemplars on histograms, or a filtered trace link by route and time.
3. **How do you keep dashboards useful?**<br/>Owners, provisioning from Git, and pruning after incident reviews.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
