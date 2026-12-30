# Phase F: Migration Planning

Previous: [Phase E: Opportunities and Solutions](../Phase-E-Opportunities-Solutions/README.md) | [ADM overview](../README.md) | Next: [Phase G: Implementation Governance](../Phase-G-Implementation-Governance/README.md)

## 1. Topic overview

Phase F turns the outline roadmap from Phase E into an agreed plan, with priorities, costs, resources and dates. It ends when the people who fund and deliver the work accept it.

## 2. Why it matters

A roadmap competes for money and people with everything else the company wants to do. Phase F is where that competition is settled. If architects leave it entirely to project managers, the order of work may be changed for scheduling convenience, and the transitions stop being safe.

## 3. Key concepts

- **Business value:** what a work package contributes to a goal.
- **Cost of delay:** what is lost by doing something later.
- **Critical dependency:** work that blocks other work.
- **Cutover:** the moment users or data move from old to new.
- **Rollback:** a tested way to return to the previous state.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Implementation and Migration Plan | A schedule of projects that will realize the target | [TOGAF] |
| Architecture Roadmap | Work packages on a timeline, showing progress from baseline to target | [TOGAF] |
| Implementation Governance Model | How the implementation will be governed in Phase G | [TOGAF] |
| Business Value Assessment Technique | Comparing work by value and risk | [TOGAF] |
| Cost of delay, cutover | Common delivery terms | [Practice] |

**Roadmap and plan differ.** The roadmap explains the *order and purpose* of change. The plan adds *projects, resources, cost and dates*.

## 5. Detailed explanation

### Objectives

1. Finalize the Architecture Roadmap and the Implementation and Migration Plan.
2. Coordinate the plan with the organization's other changes.
3. Make sure stakeholders understand the value and cost of the work packages and Transition Architectures.

### Activities

1. Confirm how the plan connects to portfolio, project and operations management.
2. Assign business value to each work package.
3. Estimate resources, timing and delivery method.
4. Prioritize by cost, benefit and risk.
5. Confirm the roadmap and update the Architecture Definition Document.
6. Complete the Implementation and Migration Plan.
7. Close the development cycle and record lessons learned.

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Outline Architecture Roadmap | Final Architecture Roadmap |
| Outline Implementation and Migration Plan | Final Implementation and Migration Plan |
| Draft Architecture Definition Document | Final Architecture Definition Document |
| Draft Architecture Requirements Specification | Final Architecture Requirements Specification |
| Implementation and Migration Strategy | Implementation Governance Model |
| Capability Assessment | Change requests from lessons learned, where needed |

### Key stakeholders

| Stakeholder | Concern |
|---|---|
| Sponsor | Value and confidence |
| Portfolio office | Fit with other programmes |
| Finance | Yearly cost, including running two systems |
| Delivery managers | Capacity and realistic dates |
| Operations | Cutover and support load |
| Business unit heads | Disruption at busy periods |

### Artifacts

The main products are deliverables: the roadmap and the plan. Useful supporting material includes a value and risk assessment, a dependency diagram, a transition state table and a cutover checklist.

### Decisions made

- Final order and dates
- Funding points, and what must be proven at each
- Cutover method for each package
- Who may change the plan

### Questions to ask

1. Which date is fixed by law or contract, and which is only a wish?
2. Which people are needed by two packages at once?
3. What will it cost to run both systems, and for how long?
4. At what point can we no longer go back?
5. If the budget fell by a third, what would we keep?

## 6. Architecture diagrams

```mermaid
gantt
    title Meridian migration plan (illustrative dates)
    dateFormat YYYY-MM-DD
    axisFormat %b %Y
    section Transition 1
    WP1 Platform foundation      :wp1, 2027-04-01, 2027-08-01
    WP3 PolicyCore upgrade       :wp3, 2027-04-01, 2027-11-15
    WP2 Customer foundation      :wp2, 2027-08-01, 2028-04-01
    Transition 1 reached         :milestone, t1, 2028-04-01, 0d
    section Transition 2
    WP4 Product configuration    :wp4, 2028-04-01, 2028-10-01
    WP5 Claims independence      :wp5, 2028-04-01, 2028-11-15
    Transition 2 reached         :milestone, t2, 2028-11-15, 0d
    section Target
    WP6 Northway migration       :wp6, 2028-11-15, 2029-10-15
    WP7 Retirement               :wp7, 2029-10-15, 2030-04-01
    Target reached               :milestone, t3, 2030-04-01, 0d
    section No major cutover
    Renewals 2027-28             :crit, f1, 2027-12-01, 2028-03-01
    Renewals 2028-29             :crit, f2, 2028-12-01, 2029-03-01
    Renewals 2029-30             :crit, f3, 2029-12-01, 2030-03-01
```

Work continues during the renewal period. Only major cutovers stop.

## 7. Real-world enterprise example

### Assessing value and risk

Scores run from 1 (low) to 5 (high) and were agreed in a workshop with business leaders.

| Work package | Value | Risk | Enables others | Planning result |
|---|---|---|---|---|
| WP1 Platform foundation | 2 | 2 | Yes | First, kept thin |
| WP2 Customer foundation | 5 | 4 | Yes | Early, with a data trial first |
| WP3 PolicyCore upgrade | 3 | 3 | No | Start now, because the risk already exists |
| WP4 Product configuration | 5 | 3 | Yes | As soon as the platform is ready |
| WP5 Claims independence | 4 | 3 | Yes | In parallel with WP4 |
| WP6 Northway migration | 3 | 5 | Yes | Late, after lessons from WP2 |
| WP7 Retirement | 4 | 2 | No | Funded now, delivered last |

The scores started the discussion but did not make the decision. By score alone, WP1 would be last, yet four packages depend on it directly or indirectly.

### Three adjustments made in this phase

1. **People.** WP2 and WP3 both needed the two engineers who know PolicyCore's customer code. WP3 was planned to finish before WP2's main migration, and both engineers began training others.
2. **Calendar.** WP2 would naturally have finished in January. Its cutover moved to March, after renewals.
3. **Funding.** Finance approved WP1 to WP3, with later packages released at each transition. WP7 was protected in writing, since retirement work is usually cut first.

### Funding checkpoint after Transition 1

| Evidence required | Threshold |
|---|---|
| Customer records correctly matched, by sample | At least 99.5% |
| Teams deploying without manual steps | All teams on the new platform |
| PolicyCore on a supported runtime | Yes |

If the evidence is missing, the plan is reviewed, not continued automatically.

## 8. Java/Spring Boot implementation perspective

### Moving users gradually

A percentage rollout must send the same customer to the same system every time:

```java
/** Decides which customers use the new service during migration. */
final class MigrationRouter {

    private final int percentage;

    MigrationRouter(int percentage) {
        if (percentage < 0 || percentage > 100) {
            throw new IllegalArgumentException("Percentage must be between 0 and 100");
        }
        this.percentage = percentage;
    }

    boolean useNewService(String customerId) {
        // floorMod, because hashCode can be negative
        return Math.floorMod(customerId.hashCode(), 100) < percentage;
    }
}
```

Raising the percentage only adds customers. Nobody already moved is sent back, unless you lower it on purpose.

Routing is the easy part. If the new service accepts writes, plan how the old system receives them, or rollback will lose data.

### Database migration order

1. Create the new schema and copy existing data.
2. Keep it up to date from the old system.
3. Compare the two, and correct differences.
4. Move reads, a group at a time.
5. Move writes. This is usually the hard point to reverse.
6. Remove the old access and code.

Steps 3 and 6 are the ones most often missing from estimates.

## 9. Azure/cloud implementation perspective

| Planning topic | What to include |
|---|---|
| Parallel running | Both environments, data transfer and support |
| Commitments | Delay long-term reservations until usage is known |
| Quotas and capacity | Request regional limits early |
| Network | Private connections can have long lead times |
| Skills | Training before the first production workload |
| Database moves | A timed rehearsal with production-sized data |

Migration tools copy data, but they do not decide its meaning. The mapping between old and new customer models still needs people.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Fixed dates or fixed scope | Fixed dates need flexible scope. Fixing both usually costs quality |
| Parallel packages or a sequence | Faster overall, but competes for the same experts |
| Full funding or staged funding | Certainty for teams against control for the business |
| Long or short parallel running | Lower risk against higher cost and double maintenance |

## 11. Common mistakes

- Planning by technical dependency only, without value.
- Treating estimates as promises.
- Leaving out parallel running, data correction and retirement.
- Scheduling a cutover at the busiest time of year.
- Assuming the same expert is available to several projects.
- Having a rollback plan that nobody has rehearsed.

## 12. Best practices

- Plan the next transition in detail, and later ones in outline.
- Agree what evidence releases the next funding.
- Protect retirement work in the budget.
- Rehearse each major cutover and record its duration.
- Review the plan whenever a transition is reached.

## 13. Interview questions

1. **How do you prioritize a roadmap?**
   Compare value, risk, dependencies and cost of delay with business leaders. Use scores to structure the conversation, then apply judgement, particularly for foundations and regulatory dates.
2. **The budget is cut by 30%. What do you do?**
   Return to the goals and transitions, keep a set that ends in a stable state, show what is delayed and its effect, and let the sponsor choose. Do not cut every package by the same amount.
3. **How do you plan a zero-downtime migration?**
   Ask first whether zero is needed, because it is expensive. If so: replicate, compare, move reads, then writes, in small groups, with rehearsed rollback.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which phase finalizes the Implementation and Migration Plan?
   A) Phase D  B) Phase E  C) Phase F  D) Phase G
   **Answer: C.** Phase E prepares the outline.
2. Why coordinate with other management frameworks in Phase F?
   A) To replace project management with the ADM
   B) To fit the plan into the enterprise's overall approach to change
   C) To avoid needing business approval
   D) To define the target data model
   **Answer: B.**
3. **Scenario.** The roadmap is technically sound, but Finance says the first visible benefit arrives after 18 months and may not support it. What is the best response?
   A) Explain that foundations always take time
   B) Reassess the value and order of work packages with stakeholders, and look for an earlier transition with real benefit
   C) Remove the foundation work
   D) Begin and hope results appear sooner
   **Best answer: B.** Making value and cost understood by stakeholders is an objective of this phase. C may make later work unsafe.

## 15. Practical exercise

1. Take your work packages from Phase E.
2. Score value and risk with someone from the business.
3. Place them on a timeline that avoids one busy period.
4. Mark the point of no return for each cutover.
5. Replan with 30% less money.

**Check:** does the reduced plan still finish in a stable state? If not, the packages are too dependent on each other.

## 16. Summary and key takeaways

- Phase F makes the roadmap affordable, agreed and scheduled.
- Scores support judgement but do not replace it.
- Plan for parallel running, data correction and retirement.
- Each funding point should depend on evidence.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Phase F, and *ADM Techniques* for migration planning
- [TOGAF Series Guide: Architecture Project Management (G188)](https://publications.opengroup.org/guides/togaf/g188)
- [Parallel Change, Martin Fowler's site](https://martinfowler.com/bliki/ParallelChange.html)
