# Phase H: Architecture Change Management

Previous: [Phase G: Implementation Governance](../Phase-G-Implementation-Governance/README.md) | [ADM overview](../README.md) | Next: [Requirements Management](../Requirements-Management/README.md)

## 1. Topic overview

Phase H keeps the architecture useful after delivery. It watches for change, checks that the expected value appears, and decides whether a change needs a small update or a new ADM cycle.

## 2. Why it matters

An architecture begins to age as soon as it is approved. Strategy, law, technology and competitors all move. Without Phase H, two things happen: the architecture is slowly ignored, or every small change causes a large debate. This phase gives change a proportionate route.

## 3. Key concepts

- **Trigger:** an event that may require the architecture to change.
- **Proportionate response:** effort that matches the size of the effect.
- **Value realization:** checking that promised benefits really arrived.
- **Technology lifecycle:** adopting, maintaining and retiring technology on purpose.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Change Request | A formal request to change the architecture | [TOGAF] |
| Simplification change | Usually reduces investment. Handled through normal change management | [TOGAF] |
| Incremental change | Gains more value from existing investment. Change management, or partial re-architecting | [TOGAF] |
| Re-architecting change | Adds investment to create new value. Goes through the ADM again | [TOGAF] |
| Technology radar | A published view of what to adopt, trial or avoid | [Practice] |

Architecture change management differs from IT service change management, which controls individual production changes.

## 5. Detailed explanation

### Objectives

1. Keep the architecture development cycle maintained.
2. Make sure the Architecture Governance Framework is carried out.
3. Make sure the Enterprise Architecture Capability meets current requirements.

### Activities

1. Establish a process for value realization.
2. Deploy monitoring tools.
3. Manage risks.
4. Analyse changes and advise on them.
5. Develop change requirements to meet performance targets.
6. Manage the governance process.
7. Start the process that implements the change.

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Change Requests, from business or technology | Architecture updates, for maintenance changes |
| Lessons learned and Compliance Assessments | Changes to the framework and principles |
| Architecture Definition Document and Roadmap | New Request for Architecture Work, for major changes |
| Performance and value measurements | Updated Statement of Architecture Work or Architecture Contract, if needed |

### How large is the change?

TOGAF's guidance considers how many stakeholders are affected **[TOGAF]**. In simplified form:

- If a change affects **two or more** stakeholders, it probably needs redesign and re-entry to the ADM.
- If it affects **only one**, it is probably suitable for change management.
- If it can be allowed under a **dispensation**, it is probably suitable for change management.

These are guides for judgement, not strict limits.

### Key stakeholders

| Stakeholder | Concern |
|---|---|
| Business owners | New opportunities, unmet benefits |
| Architecture Board | Consistency and cost of change |
| Operations | Problems that occur repeatedly |
| Finance | Whether the benefits were achieved |
| Security and compliance | New threats and laws |

### Artifacts

There are few artifacts specific to this phase. Useful records **[Practice]** are a change log, a benefits tracker, a technology lifecycle register and updated ADRs.

### Decisions made

- Accept, reject or postpone a change
- Maintain, partly redesign or begin a new cycle
- Which technologies to adopt or retire
- Whether the architecture practice itself must improve

### Questions to ask

1. Which assumption behind this architecture is no longer true?
2. Did we receive the value we promised? If not, why?
3. What are teams working around?
4. What will be unsupported within two years?
5. What would we design differently if we started today?

## 6. Architecture diagrams

```mermaid
flowchart TB
    T["Trigger: business, technology,<br/>law or lessons learned"] --> A["Assess the effect"]
    A --> Q{"How large?"}
    Q -->|"Simplification"| M["Normal change management"]
    Q -->|"Incremental"| P{"Does the existing<br/>architecture still fit?"}
    Q -->|"Re-architecting"| R["Request for<br/>Architecture Work"]
    P -->|Yes| M
    P -->|"Only in part"| S["Redesign the<br/>affected part"]
    P -->|No| R
    M --> U["Update repository"]
    S --> U
    R --> N["New ADM cycle, Phase A"]
```

## 7. Real-world enterprise example

### Four requests in one quarter

| Request | Affects | Classification | Response |
|---|---|---|---|
| Retire an unused report server | One team | Simplification | Normal change, update the catalogue |
| Add email and text updates for claims | Claims, mostly | Incremental | Use existing events, one ADR |
| Offer usage-based motor insurance | Product, Policy, Data, Claims, Legal | Re-architecting | New ADM cycle |
| Replace Kafka with a newer product | Many teams, no business need | None | Rejected, with reasons recorded |

The usage-based product needed driving data, new consent rules and continuous pricing. The existing architecture assumed that a price is set once a year. When a basic assumption fails, a new cycle is justified.

### Checking the value

Six months after Transition 2:

| Goal | Target | Result | Finding |
|---|---|---|---|
| G1, launch time | 6 weeks | 11 weeks | Product setup takes days, but legal approval takes seven weeks |
| G2, online service | 80% | 71% | Address changes still require a call |

The architecture had removed the technical delay, and the largest remaining delay was in the business process. More technology would not have helped. The next step was a return to Business Architecture for the approval process, which is precisely what Phase H should reveal.

## 8. Java/Spring Boot implementation perspective

### Manage the technology lifecycle

| Status | Meaning | Example |
|---|---|---|
| Adopt | Default for new work | The current Java LTS baseline |
| Maintain | Supported, but not for new systems | The previous LTS |
| Retire | Must be removed by a date | Java 8, Spring Boot 2 |

Java LTS releases now arrive every two years, and each Spring Boot release line has a limited support period. Upgrades are therefore *regular work*, not projects to be justified each time. Check vendor pages for current dates.

### Signals already in your systems

- Version reports from builds show how far the estate is behind.
- Deployment data shows whether services are released together.
- API usage shows which old versions can be removed.
- Repeated incident causes show structural weakness.

### Superseding an ADR

Do not edit an old decision. Write a new one, and link them:

```text
ADR-031: Use the managed event service for all domains
Status: Accepted. Supersedes ADR-009.
Context: ADR-009 chose self-managed Kafka because we needed custom
broker settings. Those are no longer used, and operating the cluster
takes about one engineer's time.
Decision: Move to the managed service by the end of Q3.
Consequences: Less operating work. Two consumers must be tested for
compatibility. We accept greater dependence on the vendor.
```

The old record explains why the past decision was reasonable. The new one explains what changed.

## 9. Azure/cloud implementation perspective

Cloud platforms change whether you act or not. Watch:

| Signal | Source |
|---|---|
| Service retirements | Azure Service Health and Azure Updates |
| Cost changes | Microsoft Cost Management |
| Improvements | Azure Advisor |
| Kubernetes version support | AKS release and support calendar |
| Policy drift | Azure Policy compliance reports |

Give each signal an owner. A retirement notice sent to an unread mailbox becomes an emergency later.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Change now or wait | Early change costs less. Waiting gives more information |
| Central or team-led upgrades | Consistent against flexible |
| Frequent small updates or occasional large ones | Constant modest effort against rare, risky projects |
| Newest technology or established | Possible advantage against proven support |

## 11. Common mistakes

- Declaring the architecture finished at go-live.
- Starting a full cycle for each request.
- Accepting technology changes with no business reason.
- Never measuring whether benefits arrived.
- Letting requests bypass the process because it is slow.
- Updating systems but not the repository.

## 12. Best practices

- Review triggers on a regular schedule, for example each quarter.
- Publish simple rules for how a change is classified.
- Compare results with the baseline measured in Phase A.
- Keep a list of assumptions and test the important ones.
- Reserve capacity for upgrades each year.

## 13. Interview questions

1. **How do you keep an architecture current?**
   Watch defined triggers, classify changes by effect, automate the collection of facts, review regularly, and update only what supports decisions.
2. **How do you decide whether to adopt a new technology?**
   Begin with an unmet need, compare it with what exists, run a small trial with success criteria, include skills and exit cost, then decide and record.
3. **A programme was delivered, but the benefits did not appear. What now?**
   Measure where the result falls short and find the real constraint. It may be process, adoption or data rather than technology. Share the finding openly.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which type of change normally requires going through the ADM again?
   A) Simplification  B) Incremental  C) Re-architecting  D) Dispensation
   **Answer: C.**
2. Which document starts a new architecture cycle after a major change?
   A) Compliance Assessment
   B) Request for Architecture Work
   C) Architecture Contract
   D) Communications Plan
   **Answer: B.**
3. **Scenario.** A new law affects customer data in five business areas. The current architecture has no way to support it. What is the best action?
   A) Ask each area to make its own change
   B) Handle it as routine maintenance
   C) Assess the impact, classify it as re-architecting, and prepare a Request for Architecture Work
   D) Wait for the next planned cycle
   **Best answer: C.** It affects several stakeholders and the existing architecture does not fit.

## 15. Practical exercise

1. List six recent changes in your organization.
2. Classify each as simplification, incremental or re-architecting.
3. Compare this with how each was handled. Where was the effort out of proportion?
4. Choose one completed project and check whether its promised benefit appeared.
5. List five technologies you use, with their end-of-support dates.

**Check:** if you cannot find the promised benefit in step 4, note what Phase A should have recorded.

## 16. Summary and key takeaways

- Architecture continues after delivery.
- Match the response to the size of the change.
- Check value, not only completion.
- Regular small upgrades prevent large modernizations.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Phase H
- [Enabling Enterprise Agility (G20F)](https://publications.opengroup.org/guides/togaf/g20f)
- [Oracle Java SE support roadmap](https://www.oracle.com/java/technologies/java-se-support-roadmap.html)
- [Spring Boot support](https://spring.io/projects/spring-boot#support)
