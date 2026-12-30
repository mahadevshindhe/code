# Requirements Management

Previous: [Phase H: Architecture Change Management](../Phase-H-Change-Management/README.md) | [ADM overview](../README.md)

## 1. Topic overview

Requirements Management is the continuous process at the centre of the ADM. It records architecture requirements, tracks how they change, and makes sure each phase works with the right set.

## 2. Why it matters

Requirements do not arrive once. They appear in workshops, laws, incidents and code reviews. If they are not managed, you build something that was correct a year ago. Traceability also protects good decisions: when someone asks why a costly control exists, you can show the reason.

## 3. Key concepts

- **Traceability:** links from goal to requirement, to building block, to test.
- **Baseline:** the agreed set at a point in time, against which change is measured.
- **Impact assessment:** what a change affects, and which phases must react.
- **Constraint:** a limit you must accept. It is not a need you can negotiate.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Requirement | A statement of need that a particular architecture or work package must meet | [TOGAF] |
| Architecture Requirements Specification | Measurable criteria that an implementation must meet to comply with the architecture | [TOGAF] |
| Requirements Impact Assessment | An assessment of what a changed requirement affects | [TOGAF] |
| Architecture Requirements Repository | The part of the repository that holds agreed requirements | [TOGAF] |
| Functional and non-functional requirement | Common engineering terms | [Practice] |

**Two documents work together.** The Architecture *Definition* Document describes the solution qualitatively. The Architecture *Requirements* Specification gives the measurable criteria.

## 5. Detailed explanation

### Objectives

1. Keep the requirements process working across all relevant ADM phases.
2. Manage requirements identified in any phase or cycle.
3. Make the relevant requirements available to each phase.

### What it does and does not do

| It does | It does not |
|---|---|
| Record and store requirements | Decide how a requirement is met |
| Track changes and priorities | Set priorities itself. The phases do so with stakeholders |
| Send changes to the affected phases | Design the solution |

### Activities

1. Identify and record requirements, often through business scenarios.
2. Agree the baseline.
3. Monitor the baseline.
4. Identify changed, new and removed requirements.
5. Assess the impact on current and earlier phases.
6. Decide, in the relevant phase, whether to act now or later.
7. Update the repository and the specification.

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Requirements from every phase | Updated Architecture Requirements Specification |
| Change Requests | Requirements Impact Assessment |
| Existing repository content | Updated Architecture Requirements Repository |

### Interaction with each phase

The [ADM overview](../README.md#requirements-management-sits-at-the-centre) shows what each phase gives and receives.

### Key stakeholders

| Stakeholder | Concern |
|---|---|
| Business owners | Their need is understood and visible |
| Product owners | Architecture needs and features are balanced |
| Delivery teams | Clear and stable enough to build |
| Compliance and audit | Evidence that obligations are met |
| Testers | Criteria that can be verified |

### Artifacts

The **Requirements catalog** is the main artifact. A traceability matrix is a useful addition.

### Decisions made

- Is this a requirement, a constraint, an assumption or a preference?
- Does the change affect completed phases?
- Which conflict needs a decision, and from whom?

### Questions to ask

1. Who needs this, and what happens without it?
2. How would we test it?
3. Is this a need, or a solution in disguise?
4. Which other requirement does it conflict with?
5. When was this last confirmed?

## 6. Architecture diagrams

```mermaid
flowchart LR
    G["Goal G2<br/>80% of requests online"] --> R["REQ-014<br/>Customer sees all<br/>policies in one view"]
    L["Regulation"] --> R2["REQ-027<br/>Claims records kept<br/>for 10 years"]
    R --> B1["ABB: customer record"]
    R2 --> B2["ABB: records retention"]
    B1 --> S1["WP2 Customer foundation"]
    B2 --> S2["WP5 Claims independence"]
    S1 --> T1["Acceptance test"]
    S2 --> T2["Retention test<br/>and audit evidence"]
```

You should be able to read it in both directions: from goal to test, and from test back to reason.

## 7. Real-world enterprise example

### A requirement changes

The ADM overview introduced Meridian's change from seven to ten years of claims retention. This is its impact assessment:

| Area | Effect | Action |
|---|---|---|
| Phase A, vision | None | None |
| Phase B, business | Claims policy text changes | Update the procedure |
| Phase C, data | Retention rule changes. Copies in reports are affected too | Reopen the data lifecycle |
| Phase D, technology | More storage. Archive tier needed | Adjust the design and cost |
| Phase F, plan | Old records must be migrated, not deleted | WP5 grows slightly |
| Phase G, contracts | WP5's contract mentions seven years | Amend it |

The most urgent item was hidden: a cleanup job, already in testing, would have deleted records after seven years. Traceability from requirement to work package found it in time.

### Requirements in conflict

| Requirement | Source |
|---|---|
| Keep claims records for ten years | Regulation |
| Delete personal data when it is no longer needed | Privacy obligations |

These seem to contradict each other. With Legal, Meridian defined which fields the claims record needs, kept those with restricted access, and removed the others on the shorter schedule. The architect's role was to make the conflict visible and precise, not to decide the law.

### Improving weak requirements

| Weak | Better |
|---|---|
| The system must be fast | 95% of policy searches finish within 500 ms at 200 requests per second |
| Must use Kafka | Policy changes reach Claims within 60 seconds, even after a Claims outage |
| Highly available | 99.9% monthly availability, measured at the gateway |

The second row matters most. "Must use Kafka" is a solution. The need behind it can be tested, and other options can meet it.

## 8. Java/Spring Boot implementation perspective

Link tests to requirements, so that evidence comes from the build:

```java
@Tag("REQ-027")
class ClaimRetentionTest {

    private final RetentionPolicy policy = new RetentionPolicy(10);

    @Test
    void keepsClaimUntilTenYearsAfterClosure() {
        LocalDate closed = LocalDate.of(2020, 3, 15);

        assertFalse(policy.mayDelete(closed, LocalDate.of(2030, 3, 14)));
        assertTrue(policy.mayDelete(closed, LocalDate.of(2030, 3, 15)));
    }
}

record RetentionPolicy(int years) {
    boolean mayDelete(LocalDate closedOn, LocalDate today) {
        return !today.isBefore(closedOn.plusYears(years));
    }
}
```

With JUnit tags, you can run every test for one requirement. When REQ-027 changes, searching for its identifier finds the affected code and tests.

The number of years should come from configuration owned by the business. The test then checks the rule, and a separate check confirms the configured value.

## 9. Azure/cloud implementation perspective

| Requirement type | How to supply evidence |
|---|---|
| Availability and speed | Service level objectives in Azure Monitor |
| Data residency | Azure Policy compliance report |
| Retention | Storage lifecycle and immutability settings |
| Recovery | Results of recovery tests |
| Traceability | Work items in Azure Boards linked to commits and tests |

A requirement measured continuously is more reliable than one checked only at release.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Trace everything or only important items | Complete, but expensive to maintain. Focus on architecturally significant requirements |
| One tool or existing tools | A single view against easier adoption |
| Stable baseline or open change | Predictable delivery against responsiveness |
| Precise early or refined later | Certainty against wasted detail |

A requirement is *architecturally significant* when changing it would alter structure, cost or risk considerably. **[Practice]**

## 11. Common mistakes

- Treating it as a phase that ends.
- Recording solutions as requirements.
- Accepting words such as "fast" or "secure" without a measure.
- Changing a requirement without telling delivery teams.
- Hiding conflicts instead of asking for a decision.
- Copying all user stories into the architecture repository.

## 12. Best practices

- Give each requirement an identifier, source, owner, measure and priority.
- Keep constraints and assumptions separate from requirements.
- Assess impact before accepting a change.
- Use the tools that teams already work in.
- Remove requirements that nobody will defend.

## 13. Interview questions

1. **How do you handle changing requirements in a long programme?**
   Expect change. Keep a baseline, assess each change across the domains and the plan, make its cost visible and let the right owner decide.
2. **How do you gather non-functional requirements?**
   Ask about consequences, not technology: what happens if this is down for an hour, or if this data is lost? Turn the answers into numbers and confirm them.
3. **A stakeholder insists on a specific product. What do you do?**
   Ask what it would give them, record that need with a measure, and evaluate the product fairly with alternatives. If the product is a real constraint, such as a contract, record it as one.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Requirements Management in the ADM is best described as:
   A) The first phase
   B) A continuous process that interacts with all phases
   C) An activity only in Phase B
   D) The final step before implementation
   **Answer: B.**
2. Which document contains measurable criteria that an implementation must meet?
   A) Architecture Vision
   B) Architecture Requirements Specification
   C) Communications Plan
   D) Request for Architecture Work
   **Answer: B.**
3. **Scenario.** During Phase F, a stakeholder raises a requirement that affects the data architecture completed in Phase C. What is the best action?
   A) Reject it, because Phase C is complete
   B) Record it, assess the impact, and revisit the affected parts of earlier phases if justified
   C) Add it to the plan without further analysis
   D) Restart the ADM from the Preliminary Phase
   **Best answer: B.**

## 15. Practical exercise

1. Choose five requirements from a real project.
2. Rewrite each with an owner, a source and a measure.
3. Mark any that are solutions, and find the need behind them.
4. Trace one from goal to test.
5. Change its value, and write an impact assessment by phase.

**Check:** can someone else follow your trace backwards, from the test to the business goal?

## 16. Summary and key takeaways

- Requirements Management is continuous and central.
- It manages requirements, while the phases address them.
- A requirement without a measure cannot be verified.
- Traceability shows what a change really affects.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Requirements Management
- [TOGAF Series Guide: Business Scenarios (G176)](https://publications.opengroup.org/guides/togaf/g176)
- [JUnit user guide](https://docs.junit.org/current/user-guide/)

---

**You have finished the ADM.** Return to the [roadmap](../../00-Learning-Roadmap/README.md) and try the Level 2 exit check: draw the ADM from memory and give one key output for each phase.
