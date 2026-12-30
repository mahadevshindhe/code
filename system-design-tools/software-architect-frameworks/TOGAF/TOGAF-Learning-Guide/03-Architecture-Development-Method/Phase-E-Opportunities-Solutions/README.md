# Phase E: Opportunities and Solutions

Previous: [Phase D: Technology Architecture](../Phase-D-Technology-Architecture/README.md) | [ADM overview](../README.md) | Next: [Phase F: Migration Planning](../Phase-F-Migration-Planning/README.md)

## 1. Topic overview

Phase E turns the gaps from Phases B, C and D into a practical approach. It groups them into work packages, chooses solution options and identifies the intermediate states that lead to the target.

## 2. Why it matters

Until now, the architecture has described *what* must change. Phase E is the first point at which it becomes deliverable work. A target without a believable path is only a wish, and this is where many architectures are quietly abandoned.

## 3. Key concepts

- **Work package:** a set of related changes that delivers a result.
- **Transition Architecture:** a stable intermediate state that delivers value by itself.
- **Dependency:** something that must happen first.
- **Building blocks:** required capabilities (ABBs) are matched to real solutions (SBBs).

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Work package | A set of actions identified to achieve one or more business objectives | [TOGAF] |
| Transition Architecture | A formal description of the architecture at a significant point between baseline and target | [TOGAF] |
| Architecture Roadmap | Work packages on a timeline that will realize the target | [TOGAF] |
| Implementation and Migration Strategy | The overall approach to carrying out the change | [TOGAF] |
| Solution Building Block (SBB) | A candidate solution that implements one or more ABBs | [TOGAF] |

## 5. Detailed explanation

### Objectives

1. Produce the first complete version of the Architecture Roadmap from the gaps and candidate components.
2. Decide whether an incremental approach is needed and, if so, identify Transition Architectures that deliver continuous value.
3. Define the overall Solution Building Blocks.

### Activities

1. Confirm how the organization handles change.
2. Identify business constraints on implementation.
3. Review and consolidate the gaps from Phases B to D.
4. Review requirements across related business functions.
5. Reconcile interoperability requirements.
6. Check dependencies.
7. Confirm readiness and risks.
8. Choose an Implementation and Migration Strategy.
9. Group changes into major work packages.
10. Identify Transition Architectures.
11. Create the initial Architecture Roadmap and outline Implementation and Migration Plan.

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Draft Architecture Definition Document | Updated Architecture Definition Document, with any Transition Architectures |
| Draft Architecture Requirements Specification | Updated Architecture Requirements Specification |
| Candidate roadmap components from B, C and D | Architecture Roadmap, first complete version |
| Capability Assessment | Implementation and Migration Strategy |
| Product and vendor information | Outline Implementation and Migration Plan |

### Implementation approaches

TOGAF describes three basic approaches **[TOGAF]**:

| Approach | Meaning | Main risk |
|---|---|---|
| **Greenfield** | Build new from the start | Ignoring what the business still depends on |
| **Revolutionary** | Switch everything at once | One very large point of failure |
| **Evolutionary** | Change in phases | A long period of running both |

### Phase E or Phase F?

| | Phase E | Phase F |
|---|---|---|
| Focus | *What* work, in which logical groups | *When*, by whom and at what cost |
| Detail | Outline | Detailed and agreed |
| Result | Initial roadmap | Final roadmap and plan |

### Key stakeholders

| Stakeholder | Concern |
|---|---|
| Portfolio and programme managers | Realistic packages |
| Sponsor and finance | Early value and total cost |
| Business unit heads | Disruption and timing |
| Delivery leads | Dependencies and capacity |
| Vendors | Scope and commercial terms |

### Artifacts

The Project Context diagram and the Benefits diagram are associated with this phase. Useful supporting tables are the consolidated gaps, solutions and dependencies matrix, and a transition architecture state table.

### Decisions made

- Overall approach to change
- Work packages and their dependencies
- Number and content of transition states
- Buy, build or reuse for each major building block

### Questions to ask

1. Which gaps disappear if we solve this one first?
2. If funding stopped after this step, would we be better off?
3. What temporary components must we build, and who will remove them?
4. Which package carries the most uncertainty, and can we test it early?
5. Is the business ready to accept this much change at once?

## 6. Architecture diagrams

```mermaid
flowchart LR
    B["Baseline<br/>shared Oracle database,<br/>two motor platforms"]
    T1["Transition 1<br/>platform ready,<br/>one customer record"]
    T2["Transition 2<br/>product rules separate,<br/>claims independent"]
    T["Target<br/>one motor platform,<br/>Northway retired"]
    B -->|"WP1, WP2, WP3"| T1
    T1 -->|"WP4, WP5"| T2
    T2 -->|"WP6, WP7"| T
```

## 7. Real-world enterprise example

### Consolidating the gaps

Phases B, C and D produced separate gaps that turned out to belong together:

| Gaps found | Phase | Work package |
|---|---|---|
| No customer owner | B | WP2 |
| Four writers of customer data | C, data | WP2 |
| No customer application | C, application | WP2 |
| No event stream | D | WP1 |

Four gaps became one business result plus one shared foundation.

### Work packages

| ID | Work package | Depends on | Result |
|---|---|---|---|
| WP1 | Platform foundation: landing zone, pipeline, monitoring, events | None | Teams can release safely |
| WP2 | Customer data foundation | WP1 | One customer record |
| WP3 | PolicyCore runtime upgrade | None | Removes unsupported software (G3) |
| WP4 | Product configuration | WP1 | Faster product launches (G1) |
| WP5 | Claims independence and online intake | WP1, WP2 | Online claims (G2) |
| WP6 | Northway migration | WP2, WP4, WP5 | One motor operation |
| WP7 | Retire Northway and remove shared database access | WP6 | Cost and risk reduced |

### Does each transition stand on its own?

| | Transition 1 | Transition 2 | Target |
|---|---|---|---|
| Business value | All policies visible to staff in one place | New products in weeks, online claims | One motor operation |
| Still temporary | Customer changes copied to PolicyCore | Two motor platforms | Nothing planned |
| Safe if funding stops? | Yes | Yes, but duplicate cost remains | Yes |

### An option that was rejected

A vendor offered a complete policy platform to replace everything in 18 months. The team compared it fairly. It would have solved duplication, but needed heavy customization for agreed-value cover and one cutover close to renewals. The decision was recorded with its reasons, because the option is likely to be suggested again.

WP3 also needed defending. Upgrading a system that will shrink looks wasteful, but PolicyCore will carry critical business for at least three more years.

## 8. Java/Spring Boot implementation perspective

### Choosing the first slice

A good first extraction from a monolith has:

| Criterion | Customer | Product rules | Full Policy module |
|---|---|---|---|
| Clear business value | High | High | High |
| Few dependencies | Medium | Medium | Low |
| Data can be separated | Difficult, but necessary | Yes | Difficult |
| Can be reversed | Yes, with routing | Yes | Hardly |

Avoid starting with the easiest piece if it proves nothing, or the largest piece because it matters most. Choose one that is *valuable and teaches you about the hardest risk*.

### Temporary code is still architecture

Transition states need synchronizers, adapters and feature flags. Give each one:

- an owner
- a removal condition, such as "no reads of `CUST_MASTER` for 30 days"
- a work package that includes its removal

For example, mark it in code: `@Deprecated(since = "2.1", forRemoval = true)`, with a reference to the work item. Java warns anyone who still uses it.

### Prove the uncertain part

Before confirming WP2, build a small test with a copy of *protected or masked* data to measure match quality. A short experiment can change the whole roadmap.

## 9. Azure/cloud implementation perspective

Match migration options to applications, not to the whole portfolio:

| Option | Meaning | Meridian example |
|---|---|---|
| Rehost | Move with little change | Possible for ReportMart's scheduled jobs |
| Replatform | Small changes to use managed services | BrokerPortal to containers |
| Refactor | Change the structure | ClaimsDesk |
| Rebuild | Create again | CustomerWeb |
| Replace | Buy a product or SaaS | Not chosen here |
| Retain | Leave in place for now | BillingHub |
| Retire | Switch off | Northway Motor |

These names are common cloud migration terms, and lists vary between sources. **[Practice]**

The landing zone belongs in the first work package. Moving workloads before network, identity and policy are ready usually means moving them twice.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Few large packages or many small ones | Large packages are easier to fund. Small ones reduce risk and give earlier learning |
| Value first or foundation first | Value earns support. Foundations avoid rework. Combine a thin foundation with an early result |
| One vendor platform or combined components | Simpler responsibility against flexibility |
| More transition states | Lower risk per step, but more temporary work |

## 11. Common mistakes

- Creating one project for each gap.
- Making the first year all infrastructure, with nothing visible to the business.
- Calling a half-finished system a Transition Architecture.
- Choosing a product before consolidating the requirements.
- Forgetting to plan removal and retirement.
- Leaving out training and organizational change.

## 12. Best practices

- Consolidate gaps across all domains before forming packages.
- Describe each package by its result, not its technology.
- Test every transition with "What if funding stops here?"
- Put the highest-risk assumption as early as possible.
- Keep rejected options and their reasons.

## 13. Interview questions

1. **How do you turn a target architecture into a roadmap?**
   Consolidate gaps, group them by business result, map dependencies, define stable intermediate states, then order the work by value, risk and capacity.
2. **What makes a good Transition Architecture?**
   It works in production, delivers value, reduces risk for the next step and could be left in place if plans change.
3. **How do you justify foundation work to the business?**
   Link it to the results that depend on it, keep it as small as possible, and deliver it with a visible business result.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which phase produces the first complete version of the Architecture Roadmap?
   A) Phase B  B) Phase D  C) Phase E  D) Phase G
   **Answer: C.** Phases B to D provide candidate components. Phase F finalizes the roadmap.
2. When are Transition Architectures needed?
   A) Always, in every project
   B) When the target will be reached incrementally
   C) Only for technology changes
   D) Only after implementation begins
   **Answer: B.**
3. **Scenario.** Phases B to D found 40 gaps. Delivery managers have started creating 40 projects. What is the best advice?
   A) Approve them so that work can start
   B) Consolidate the gaps, identify dependencies and group them into work packages linked to business results
   C) Deliver only the technology gaps first
   D) Return to the Preliminary Phase
   **Best answer: B.** Separate projects would repeat work and miss dependencies.

## 15. Practical exercise

1. Collect at least eight gaps from your earlier exercises.
2. Group them into three to five work packages.
3. Draw the dependencies.
4. Define two Transition Architectures.
5. List every temporary component and its removal condition.

**Check:** explain each transition to a business colleague without naming a technology. If you cannot say what improves, combine it with another step.

## 16. Summary and key takeaways

- Phase E connects architecture to delivery.
- Group gaps by result, not by domain.
- A transition state must be useful and safe by itself.
- Temporary components need owners and an end date.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Phase E, and *ADM Techniques* for migration planning
- [An Approach to Selecting Building Blocks (G248)](https://publications.opengroup.org/guides/togaf/g248)
- [A Practical Approach to Application Portfolio Consolidation (G18B)](https://publications.opengroup.org/guides/togaf/g18b)
