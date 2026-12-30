# 7. Solution Evaluation

Previous: [Requirements Analysis and Design Definition](06-requirements-analysis-and-design.md) | [Index](README.md) | Next: [Competencies and Perspectives](08-competencies-and-perspectives.md)

**In one sentence:** measure whether the solution gives the expected value, find what limits it, and recommend what to do.

Many teams stop at go-live. This knowledge area starts when something is in use. That can be a prototype, a pilot, a beta or a full release, so you need not wait for the end.

## The five tasks

| Task | Question | Main output |
|---|---|---|
| Measure Solution Performance | What is happening? | Solution Performance Measures |
| Analyze Performance Measures | What do the numbers mean? | Solution Performance Analysis |
| Assess Solution Limitations | What **inside** the solution reduces value? | Solution Limitation |
| Assess Enterprise Limitations | What **outside** the solution reduces value? | Enterprise Limitation |
| Recommend Actions to Increase Solution Value | What should we do? | Recommended Actions |

```mermaid
flowchart LR
    M["Measure"] --> A["Analyse"]
    A --> S["Solution<br/>limitations"]
    A --> E["Enterprise<br/>limitations"]
    S --> R["Recommend<br/>actions"]
    E --> R
    R -->|"new need"| N["Strategy Analysis"]
```

## Example: Meridian's claim status page

Three months after launch. The target is 5,000 status calls a month after 12 months.

| Measure | Before | Target | Now |
|---|---:|---:|---:|
| Status calls a month | 10,000 | 5,000 | 8,100 |
| Customers who open the page | 0% | 60% | 22% |
| Page availability | n/a | 99.9% | 99.95% |
| Status older than one day | n/a | under 1% | 0.4% |

**The software works well. The value is not there yet.** A technical dashboard would be green.

| Limitation | Kind | Evidence |
|---|---|---|
| Customers must register before seeing a status | Solution | 48% leave at the registration page |
| Handlers do not mention the page | Enterprise | Call samples, and no change to the call script |
| Handlers are measured by calls answered | Enterprise | Team targets reward more calls |

### Recommended actions

1. Send a secure one-time link by text message. No registration needed.
2. Change the call script.
3. Change the team measure from calls answered to problems solved.

Two of these three need no code.

## Good measures

- Record the **starting value** before you change anything.
- Combine numbers (calls) with opinions (customer comments).
- Mix **leading** measures (page visits, early sign) and **lagging** ones (calls, final result).
- Check for other causes. A mild winter also reduces claims.
- Give each measure an owner and a review date.

## What you can recommend

Do nothing. Change the organization or process. Remove needless steps or interfaces. Improve or extend the solution. Replace it. **Retire it.**

When considering replacement or retirement, look at continuing cost against initial cost, opportunity cost and necessity. Ignore **sunk cost**: money already spent cannot be recovered, and is not a reason to continue.

## Architect's view: build measurement in

**[Practice]** You cannot evaluate what you did not record. Treat business measures as requirements, and emit them from the code. With Micrometer in Spring Boot:

```java
@Service
class ClaimStatusMetrics {
    private final MeterRegistry registry;

    ClaimStatusMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    void statusViewed(String channel) {
        registry.counter("claim.status.viewed", "channel", channel).increment();
    }
}
```

Keep tag values few and fixed, such as `web` and `sms`. Never use a customer or claim number as a tag. It creates huge numbers of time series, and puts personal data into monitoring.

On Azure, send these to Azure Monitor, and show them on one dashboard beside availability and latency.

| Technical measure | Business question |
|---|---|
| Error rate | How many claims were abandoned? |
| Latency | At what waiting time do customers leave? |
| Cloud cost | What is the cost of each claim? |

## Common mistakes

- "Delivered on time" reported as success.
- No starting value.
- Blaming the software for a process or training problem.
- Closing the project team before the first review.

## Check yourself

1. Staff avoid a new system because their targets reward the old way. Which limitation is this?
2. "We spent two million on it, so we must keep it." What is wrong?

<details><summary>Answers</summary>

1. Enterprise limitation.
2. That is a sunk cost. Compare only future cost and future value.

</details>

## Remember

- Working software is not the same as value.
- Limits may be inside the solution or around it.
- Plan the measurement before the build.
