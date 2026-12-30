# From Strategy to Roadmap

[Module index](README.md) | Next: [Portfolio and legacy decisions](02-portfolio-and-legacy.md)

## 1. Topic overview

This note follows the path from **business strategy** to an agreed **transformation roadmap**, through current state, target state, gaps, transition architectures and migration strategy.

The phase notes explain each step in detail. Here the subject is how they fit together at enterprise scale.

## 2. Why it matters

Strategy documents say *where* the company wants to go. Project lists say *what* people are doing. In many organizations nobody can show how the two connect. Making that connection visible is probably the most valuable single thing an enterprise architect does.

## 3. Key concepts

- **Alignment:** each investment can be traced to a goal, and each goal has investment.
- **Current state (baseline):** what exists now, described only as far as decisions need.
- **Target state:** the agreed destination for a period.
- **Transition:** a stable, useful state on the way.
- **Roadmap:** the order of change, with reasons.
- **Migration strategy:** the overall approach to getting there.

## 4. TOGAF terminology

| Term | Where it is developed | Label |
|---|---|---|
| Baseline and Target Architecture | Phases B, C, D | [TOGAF] |
| Gap analysis | B, C, D, consolidated in E | [TOGAF] |
| Transition Architecture | Phase E | [TOGAF] |
| Architecture Roadmap | Begun in B, completed in E and F | [TOGAF] |
| Implementation and Migration Strategy | Phase E | [TOGAF] |
| Business capability, value stream | Phase B, with Series Guides | [TOGAF], [Series Guide] |

## 5. Detailed explanation

### 1. Align with strategy

Translate each goal into the capabilities that must improve:

| Goal says | Ask |
|---|---|
| "Grow in the broker channel" | Which capabilities do brokers feel? |
| "Reduce cost by 10%" | Where is the cost, and what drives it? |
| "Become digital" | What will customers be able to do that they cannot do now? |

If a goal cannot be translated, return to its owner. It is better to discover unclear strategy in week two than in year two.

### 2. Describe the current state, with limits

Stop when more detail would not change a decision. For most areas, that means capabilities, applications, main data, main connections, cost and lifecycle dates.

### 3. Describe the target

A useful target is specific enough to *refuse* something. "Modern, flexible and secure" refuses nothing. "One system of record for each customer" does.

Choose a horizon of about three years. Beyond that, describe direction rather than structure.

### 4. Find the gaps

Classify each item: *keep, change, new* or *remove*. Look especially for what is missing without intention. See [gap analysis](../06-Architecture-Techniques/02-analysing-the-change.md).

### 5. Design transitions

A good transition architecture:

- delivers value by itself
- can run for a long time if the next step is delayed
- reduces risk for what follows
- has a list of temporary parts, with an end for each

### 6. Choose a migration strategy

| Strategy | Use when | Main danger |
|---|---|---|
| **Replace part by part** (strangler) | Large, valuable old system | It never finishes |
| **Parallel run** | Results must be proved equal | Double cost |
| **One cutover** | Small, or impossible to divide | One large failure |
| **By customer group or region** | Users can be separated | Two sets of rules for a time |

### 7. Build the roadmap

Order by value, risk, dependency and the ability of people to accept change. Show *decisions* on the roadmap as well as deliveries.

## 6. Architecture diagrams

```mermaid
flowchart TB
    S["Strategy and goals"] --> CA["Capabilities<br/>to improve"]
    CA --> BA["Current state"]
    CA --> TA["Target state"]
    BA --> GA["Gaps"]
    TA --> GA
    GA --> OP["Options and<br/>migration strategy"]
    OP --> TR["Transitions"]
    TR --> RM["Roadmap"]
    RM --> FU{"Affordable, and can<br/>people absorb it?"}
    FU -->|"No"| OP
    FU -->|"Yes"| GO["Commit to the next<br/>step only"]
    GO --> LE["Measure and learn"]
    LE --> S
```

## 7. Real-world enterprise example

### Meridian on one page

| Goal | Capability | Gap | Work package | Value appears |
|---|---|---|---|---|
| **G1** New product in 6 weeks | Product Configuration | Rules are in code | WP1, WP4 | Transition 2 |
| **G2** 80% online | Customer Information | Four owners of one fact | WP1, WP2 | Transition 1 |
| | Claims Intake | Phone only | WP5 | Transition 2 |
| **G3** Supported software | Technology | Java 8, old server | WP3, WP7 | Transition 1 and target |

### Four projects that did not fit

The same table was used to test the existing project list. Of 27 projects, four had no link to a goal:

| Project | Result |
|---|---|
| New intranet design | Stopped |
| Second reporting tool | Stopped, need met by an existing one |
| Oracle upgrade | *Link found:* keeps PolicyCore supported until 2030. Kept, with a smaller scope |
| Chat pilot | Paused until there is online service to support |

The Oracle example is a reminder: "no visible link" is a question, not a verdict.

### What people could absorb

The first roadmap changed the work of claims staff three times in seven months: a new customer screen, online intake and new approval rules. The Head of Claims agreed with each change, but not with all three. They were combined into two, with six weeks of quiet between them. The roadmap became one month longer and much more likely to succeed.

## 8. Java/Spring Boot implementation perspective

Part-by-part replacement needs a place to *redirect* work:

| Where | Technique |
|---|---|
| At the edge | Gateway routes by path or customer group |
| Inside the monolith | An interface with old and new implementations (branch by abstraction) |
| In the data | Outbox or change data capture sends changes to the new owner |

Branch by abstraction in the old Java code:

1. Put an interface in front of the function.
2. Keep the old implementation behind it.
3. Add a second implementation that calls the new service.
4. Compare results, without using the new one yet.
5. Switch by group, then delete the old one.

Step 5 has two halves. Track the second half on the roadmap.

## 9. Azure/cloud implementation perspective

| Roadmap topic | Azure consideration |
|---|---|
| First foundation | Landing zone with one real workload |
| Two environments at once | Budget for overlap |
| Hybrid transition | Private link, DNS and identity for years, not weeks |
| Provider dates | Service retirements belong on the roadmap |
| Regional choice | Check that needed services exist in both regions |

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Detailed or outline target | Certainty against freedom to learn |
| Value first or foundation first | Early support against later speed |
| Many small transitions or a few large | Flexibility against overhead |
| Fund all or in steps | Security for teams against control |

## 11. Common mistakes

- Documenting the current state for months.
- A target that nobody could disagree with.
- Transitions that are only project dates.
- A roadmap without removals.
- Ignoring the people who must change three times.
- Presenting a three-year plan as a promise.

## 12. Best practices

- Put strategy, gaps and projects in one table.
- Commit to the next step, and outline the rest.
- Name the temporary parts of each transition.
- Show decisions and removals on the roadmap.
- Review the roadmap when evidence arrives, at least each quarter.

## 13. Interview questions

1. **How do you align architecture with business strategy?**
   I translate goals into capabilities, assess the gaps, and connect every work package to a gap. Then I use the same table to question projects with no link.
2. **The strategy keeps changing. How can you plan?**
   Keep capabilities and principles stable, commit only to the next transition, and choose steps that are useful in more than one future.
3. **How do you know that a transition architecture is good?**
   We could stop there. It gives value, is safe to operate, and its temporary parts are known.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. An architecture that shows the enterprise at a significant state between Baseline and Target is a:
   A) Strategic Architecture
   B) Transition Architecture
   C) Foundation Architecture
   D) Reference Architecture
   **Answer: B.**
2. In which phases are candidate roadmap components first identified?
   A) Only Phase F  B) Phases B, C and D  C) Phase G  D) Preliminary Phase
   **Answer: B.**
3. **Scenario.** Gap analysis results from Phases B, C and D have been collected. Several gaps from different domains concern the same business problem. What should be done next?
   A) Give each gap its own project
   B) Consolidate the gaps, examine their dependencies, and group them into coherent work packages
   C) Begin implementation
   D) Return to the Preliminary Phase
   **Best answer: B.**

## 15. Practical exercise

1. Write three goals of your organization with measures.
2. Connect them to capabilities, gaps and current projects.
3. Find a goal without a project, and a project without a goal.
4. Design one transition that would be useful if funding stopped.
5. List how often each department must change in the next year.

**Check:** show your table to a business leader. Do they recognize their strategy?

## 16. Summary and key takeaways

- The chain from goal to value must be visible.
- A target is useful when it can refuse something.
- A transition is a place where you could stop.
- People's capacity for change limits the roadmap.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*
- [Business Capabilities, Version 2 (G211)](https://publications.opengroup.org/guides/togaf/g211)
- [Strangler Fig Application, Martin Fowler](https://martinfowler.com/bliki/StranglerFigApplication.html)
- [Branch by Abstraction, Martin Fowler](https://martinfowler.com/bliki/BranchByAbstraction.html)
