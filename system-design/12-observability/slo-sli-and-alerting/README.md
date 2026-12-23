# SLOs, SLIs and Alerting

> Status: DONE. Notes only, no runnable code.

## 1. Concept

| Term | Meaning | Example |
|---|---|---|
| **SLI** (indicator) | A measured ratio: good events ÷ valid events | Share of checkouts without a server error |
| **SLO** (objective) | The internal target for it, over a period | 99.9 % over 30 days |
| **SLA** (agreement) | A contract with consequences | 99.5 %, otherwise a refund |
| **Error budget** | 100 % − SLO: the failures you may have | 0.1 % |

```mermaid
flowchart LR
    U["What do users<br/>need?"] --> I["SLI<br/>measure it"] --> O["SLO<br/>set the target"] --> B["Error budget<br/>what may fail"]
    B --> A["Alert when it<br/>burns too fast"]
    B --> D["Decide: features<br/>or reliability"]
```

Keep the SLO **stricter** than the SLA, so that you notice problems before they cost money.

## 2. Why It Matters for an Architect

- **"The system must always be available" is not a requirement.** 99.9 % and 99.99 % are, and they lead to different architectures and costs.
- **It ends the argument between speed and stability**, because both sides look at the same number.
- **Alerts based on it are fewer and more serious.** People who are woken for nothing stop reacting.
- **It limits your dependencies.** You cannot promise more than the services you cannot do without.

> **Code:** `serial` and `redundant` in [`AvailabilityMath`](../../01-fundamentals/availability-and-reliability/src/main/java/com/sysdesign/availability/math/AvailabilityMath.java) calculate what a chain of dependencies can achieve. The basics are in [Availability and Reliability](../../01-fundamentals/availability-and-reliability#10-sli-slo-sla-and-error-budgets).

## 3. Scenario: Choosing an SLI

A good SLI goes down when users are unhappy, and stays up when they are not. "CPU below 80 %" is no SLI, because no user feels it.

| Kind of system | SLI |
|---|---|
| Request and response | **Availability:** requests without a 5xx. **Latency:** requests faster than 300 ms |
| Pipeline, messaging | **Freshness:** events processed within 60 s |
| Batch job | **Completed** by 6:00 with full data |
| Storage | **Durability:** data that can be read back |

```mermaid
flowchart LR
    C["User device<br/>closest to the truth, noisy"] --> L["Load balancer<br/>good compromise"] --> S["Service metrics<br/>simple, but blind when<br/>the service is down"]
```

If the service is down completely, it reports no errors, and an SLI measured inside it shows nothing. So measure at the load balancer, or add **synthetic checks** from outside.

**Decide what counts:**

| Response | Counts as |
|---|---|
| 5xx, timeout | Bad |
| 4xx | Normally good: the client made a mistake. But watch for a sudden rise after a release |
| 429 | Bad if a normal customer meets it |
| 200 with an error in the body | Bad, but invisible in HTTP metrics |
| Health checks, bots | Not valid events: exclude them |

That fourth line is real: in the test application, a handler caught an exception and answered normally. The log contained an `ERROR`, the metric said `status="200"`.

## 4. The Error Budget

| SLO | Budget in 30 days | As complete downtime |
|---|---|---|
| 99 % | 1 % | 7.2 hours |
| 99.5 % | 0.5 % | 3.6 hours |
| 99.9 % | 0.1 % | 43 minutes |
| 99.95 % | 0.05 % | 22 minutes |
| 99.99 % | 0.01 % | 4.3 minutes |

With 99.99 %, a person cannot rescue you: reading the alert already takes four minutes. That target requires automatic failover, and usually several regions.

**The budget is there to be spent**, on releases, experiments and maintenance. Agree on the consequences *before* it is empty:

```mermaid
flowchart TB
    Q{"Budget left?"} -->|"more than 50 %"| F["Release freely,<br/>experiment"]
    Q -->|"less than 50 %"| C["Smaller releases,<br/>canary"]
    Q -->|"empty"| S["Only fixes and<br/>reliability work"]
    S --> R["Review the causes"]
```

If the budget is always full, the target is too low or you are too cautious. If it is always empty, the target is unrealistic or reliability is under-funded.

**How to choose the number:** begin with what the system achieves today, and ask from which point users really complain. Each additional nine costs considerably more, and users on a mobile network cannot distinguish 99.99 % from 99.999 %.

## 5. Scenario: An Alert Based on Burn Rate

A simple alert "error rate > 0.1 % for 5 minutes" wakes people for trifles. The **burn rate** says how fast the budget is being used:

```
burn rate = error rate / (1 − SLO)

SLO 99.9 %, error rate 2 %:  0.02 / 0.001 = 20   →  the 30-day budget lasts 1.5 days
```

| Burn rate | Long window | Short window | Budget used in the long window | Reaction |
|---|---|---|---|---|
| **14.4** | 1 h | 5 min | 2 % | Page |
| **6** | 6 h | 30 min | 5 % | Page |
| **1** | 3 days | 6 h | 10 % | Ticket |

The **long** window ensures that it matters. The **short** window ensures that it is *still* happening, and ends the alert soon after recovery.

```yaml
groups:
  - name: checkout-slo
    rules:
      - record: checkout:error_ratio:rate5m
        expr: |
          sum(rate(http_server_requests_seconds_count{job="checkout", status=~"5.."}[5m]))
            / sum(rate(http_server_requests_seconds_count{job="checkout"}[5m]))
      - record: checkout:error_ratio:rate1h
        expr: |
          sum(rate(http_server_requests_seconds_count{job="checkout", status=~"5.."}[1h]))
            / sum(rate(http_server_requests_seconds_count{job="checkout"}[1h]))

      - alert: CheckoutErrorBudgetFastBurn
        expr: checkout:error_ratio:rate1h > 14.4 * 0.001 and checkout:error_ratio:rate5m > 14.4 * 0.001
        labels: { severity: page }
        annotations:
          summary: "Checkout is burning its 30-day error budget more than 14 times too fast"
          runbook: "https://runbooks.example.com/checkout-errors"
```

Alert rules are code, so **test them**. Results from `promtool test rules` for this rule:

| Situation | Alert |
|---|---|
| Constant 0.05 % errors | No |
| Constant 2 % errors | Yes |
| Total failure, after 1 minute | **Yes** |
| 10 minutes after recovery | **No longer** |

```yaml
# slo-test.yml, run with: promtool test rules slo-test.yml
rule_files: [slo-rules.yml]
evaluation_interval: 1m
tests:
  - interval: 1m
    input_series:
      - { series: 'http_server_requests_seconds_count{job="checkout",status="200"}', values: '0+9995x180' }
      - { series: 'http_server_requests_seconds_count{job="checkout",status="500"}', values: '0+5x180' }
    alert_rule_test:
      - { eval_time: 2h, alertname: CheckoutErrorBudgetFastBurn, exp_alerts: [] }
```

**With little traffic this does not work well.** With 10 requests per hour, one error is a 10 % error rate. Use longer windows, a minimum number of requests, or synthetic traffic.

### Latency as an SLO

"99 % of checkouts are faster than 300 ms" is a ratio too, so the same method applies:

```promql
sum(rate(http_server_requests_seconds_bucket{job="checkout", le="0.3"}[1h]))
  / sum(rate(http_server_requests_seconds_count{job="checkout"}[1h]))
```

The boundary `le="0.3"` exists only if you configure `management.metrics.distribution.slo.http.server.requests: 300ms`. See [Metrics](../metrics-micrometer-prometheus#6-scenario-percentiles-that-lie).

## 6. Scenario: From 200 Alerts to 5

A team receives 200 alerts per week, almost all about CPU, memory and restarts. A real failure is noticed by customers first.

```mermaid
flowchart TB
    A["Existing alert"] --> Q1{"Are users affected,<br/>or will they be soon?"}
    Q1 -->|no| D["Dashboard only"]
    Q1 -->|yes| Q2{"Must a person act<br/>now?"}
    Q2 -->|no| T["Ticket for<br/>working hours"]
    Q2 -->|yes| Q3{"Is the action always<br/>the same?"}
    Q3 -->|yes| AU["Automate it"]
    Q3 -->|no| P["Page, with runbook"]
```

| Symptom: page | Cause: dashboard |
|---|---|
| Checkout errors burn the budget | A pod restarted |
| Orders are confirmed 10 minutes late | CPU at 85 % |
| Login takes 5 seconds | GC pause of 400 ms |

**Exceptions:** page for a cause when it will *certainly* lead to failure and there is still time: disk full in four hours, certificate expires in three days, database connections at 95 %.

Every page needs four things: what is broken **for users**, how badly, a link to the dashboard, and a **runbook** with first steps. Aim for at most a few pages per on-call shift, and review each one: was it necessary?

## 7. Scenario: Who Watches the Monitoring?

At night Prometheus itself fails. No alerts, so everything seems fine.

- A **dead man's switch:** an alert that *always* fires. An external service calls you when it stops arriving.
- A **synthetic check from outside**, independent of your own infrastructure.
- Do not run monitoring only in the cluster that it monitors.

Similarly, watch for missing data with `absent(up{job="checkout"} == 1)`, which also fires when all instances are gone.

## 8. When It Happens: The Course of an Incident

```mermaid
flowchart LR
    D["Detect"] --> T["Assess<br/>who is affected?"] --> M["Mitigate<br/>roll back, switch off,<br/>fail over"] --> F["Find the cause"] --> P["Review<br/>without blame"] --> I["Improve"]
    I -.-> D
```

**Mitigate first, explain later.** Rolling back is almost always quicker than understanding. That requires releases which *can* be rolled back; see [Deployment Strategies](../../13-cloud-and-devops/deployment-strategies).

A blameless review asks *why the system allowed it*, not who did it. Its result is a small number of measures with owners and dates.

| Number | Measures | Improved by |
|---|---|---|
| **MTTD** | Time to detect | Better SLIs and alerts |
| **MTTR** | Time to recover | Rollback, runbooks, observability |
| **MTBF** | Time between failures | Tests, redundancy |

> **Code:** `fromMtbfMttr` in [`AvailabilityMath`](../../01-fundamentals/availability-and-reliability/src/main/java/com/sysdesign/availability/math/AvailabilityMath.java) shows that halving the recovery time helps as much as doubling the time between failures.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Strict vs relaxed SLO | Satisfied users; slow, expensive | Fast delivery; risk of losing trust |
| Rolling vs calendar window | Reflects user experience | Simple for reports; starts at zero on the 1st |
| Fast vs reliable alerts | Early; more false alarms | Few false alarms; later |
| Per service vs per user journey | Clear ownership | What users experience; responsibility is shared |
| Request-based vs time-based | Weighted by traffic | Easy to explain; a quiet night counts like the busiest hour |

## 10. Anti-patterns

- **SLO of 100 %.** Then no release is permitted.
- **SLOs copied from another company.**
- **50 SLOs for each service.** One to three per important journey are enough.
- **An SLO without consequences.** Then it is only a chart.
- **Alerts without a runbook.**
- **Alerts that are ignored but never deleted.**
- **Averages as an SLI.**
- **SLOs used to judge people.** The numbers will soon look wonderful and mean nothing.

## 11. Design Checklist

- [ ] The most important user journeys are known
- [ ] Each has one to three SLIs, measured as close to the user as possible
- [ ] Targets are agreed with the business and compared with current performance
- [ ] The SLO is stricter than the SLA and possible with the given dependencies
- [ ] An error budget policy exists in writing
- [ ] Pages use burn rates with two windows
- [ ] Alert rules are versioned and tested
- [ ] Every page has a runbook and concerns users
- [ ] Monitoring is monitored from outside
- [ ] Incidents are reviewed without blame, and measures are followed up
- [ ] SLOs are reviewed at least twice a year

---

## 12. Interview Questions

1. **SLI, SLO, SLA?**
   The measured value, the internal target, and the contract with consequences.

2. **What is an error budget for?**
   It makes the permitted unreliability explicit and decides when stability takes priority over features.

3. **Why not 100 %?**
   It is impossible, costs without limit, and users cannot notice it because their own network fails more often.

4. **What is a burn rate?**
   The speed at which the budget is used. A rate of 1 uses it exactly over the period, 14.4 uses 2 % in one hour.

5. **Why two windows?**
   The long one filters out trifles, the short one ends the alert soon after recovery.

6. **Alert on CPU usage?**
   Normally not. High CPU without effect on users is good utilisation. Alert on latency and errors.

7. **Your service depends on three services with 99.9 % each. Can you promise 99.95 %?**
   Not if each is required: the chain achieves about 99.7 %. You need redundancy, caches or fallbacks.

8. **How do you introduce SLOs to a sceptical organisation?**
   With one important journey, measured for a month without a target. Then agree on the target and policy together, and use it for one real decision.

---

## 13. References

- Google, *Site Reliability Engineering*, chapter 4, *Service Level Objectives* (sre.google)
- Google, *The Site Reliability Workbook*, chapters 2 and 5, *Implementing SLOs* and *Alerting on SLOs*
- Alex Hidalgo, *Implementing Service Level Objectives* (2020)
- Rob Ewaschuk, *My Philosophy on Alerting*
- Prometheus documentation, *Alerting rules* and *Unit testing for rules* (prometheus.io)
- John Allspaw, *Blameless PostMortems and a Just Culture* (Etsy, 2012)
