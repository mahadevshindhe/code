# Decisions, Exceptions and Technical Debt

Previous: [Standards, compliance and contracts](02-standards-compliance-contracts.md) | [Module index](README.md) | Next: [Worked review](04-worked-board-review.md)

## 1. Topic overview

This note covers three records that keep an architecture honest: **Architecture Decision Records**, which explain choices; **exceptions**, which allow departures for a time; and the **technical debt register**, which shows what past choices still cost.

## 2. Why it matters

Organizations forget. Two years later, nobody knows why a service has its own database engine, whether the exception was meant to last, or who agreed to it. People then repeat the discussion, or are afraid to change anything. Short records prevent both.

## 3. Key concepts

| Record | Question | Ends when |
|---|---|---|
| **ADR** | Why did we choose this? | A later ADR replaces it |
| **Exception** | Why may this depart from the rule? | Its end date or condition is reached |
| **Debt item** | What does this cost us, and will we fix it? | It is repaid, or accepted knowingly |

An exception is often the *beginning* of technical debt. Connect the two records.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Dispensation | Approved departure from the architecture, for a period and under conditions | [TOGAF] |
| Governance record or log | A record of governance activity in the repository | [TOGAF] |
| Architecture Decision Record | A short document about one decision | [Practice] |
| Exception, waiver | Common names for a dispensation | [Practice] |
| Technical debt | Future cost created by a present shortcut or by ageing | [Practice] |

ADRs and technical debt are not TOGAF terms, but they fit well with its governance records.

## 5. Detailed explanation

### Architecture Decision Records

Common sections are **title**, **status**, **context**, **decision** and **consequences**. Two additions are useful:

- **options considered**, with reasons for rejection
- **revisit if**, the condition that should reopen the decision

| Write an ADR when | Skip it when |
|---|---|
| The choice is hard to reverse | It follows an existing standard |
| It affects other teams | It is local and easy to change |
| People disagreed | Nobody would ask about it later |

Do not rewrite an accepted ADR. If circumstances change, write a new one that supersedes it.

### Exception management

A request should answer:

1. Which rule, and which part of the solution?
2. Why can it not be followed now?
3. What risk does this create, and who accepts it?
4. What limits the risk meanwhile?
5. When and how does it end?

Possible results:

| Result | When |
|---|---|
| **Refuse** | Risk is too high, or the need is a preference |
| **Allow for a time** | A real obstacle that will be removed |
| **Change the standard** | The reason applies to many teams |
| **Accept permanently** | A justified special case, recorded as a decision |

Never disguise the fourth result as the second. A "temporary" exception renewed five times is a permanent decision that nobody has made.

### Technical debt

Not every imperfection is debt worth managing. Record it if it has a continuing cost.

| Source | Example |
|---|---|
| **Deliberate** | Shortcut to meet a legal date |
| **Accidental** | A better design became clear later |
| **Ageing** | A framework reached the end of support |
| **Structural** | Shared database between domains |

Describe debt in business terms: *interest* is what you pay regularly, and *principal* is the cost to repair it.

> Interest: each product change needs an extra three days of regression testing. Principal: about eight weeks of work.

### Deciding what to repay

| | Low interest | High interest |
|---|---|---|
| **Low principal** | Repay when you are working there | **Repay now** |
| **High principal** | Accept, and review yearly | Plan as a work package |

Code that nobody changes may be ugly and still cost nothing.

## 6. Architecture diagrams

```mermaid
stateDiagram-v2
    [*] --> Requested
    Requested --> Refused: risk too high
    Requested --> Active: approved with end date
    Active --> Closed: now conforms
    Active --> Expiring: 30 days left
    Expiring --> Closed: now conforms
    Expiring --> Decision: cannot conform
    Decision --> Active: extended once, with new evidence
    Decision --> Permanent: accepted in an ADR
    Decision --> StandardChanged: rule was wrong
    Refused --> [*]
    Closed --> [*]
    Permanent --> [*]
    StandardChanged --> [*]
```

The *Decision* state is the important one. An exception never continues only because nobody looked at it.

## 7. Real-world enterprise example

### An exception from request to end

| Field | Content |
|---|---|
| **ID** | EXC-007 |
| **Rule** | STD-003, no direct reads of another domain's data |
| **Where** | Claims Service, one PolicyCore table |
| **Reason** | The Policy API has no historical cover dates until August |
| **Risk** | A change to the table may break Claims |
| **Risk owner** | Claims product manager |
| **Limits** | Read-only account, one adapter class, daily test of the table structure |
| **Ends** | After 90 days. The database account expires on the same day |
| **Result** | Closed on day 81 |

### Technical debt register

| ID | Debt | Interest | Principal | Decision |
|---|---|---|---|---|
| TD-01 | Shared Oracle schema | Coordinated releases, about 12 days each | WP5 and WP7 | In the roadmap |
| TD-02 | PolicyCore's 14 report variants | Half a day each month | 10 weeks | Accept, since reports will be retired |
| TD-03 | No automated tests for the renewal batch | Two people for three nights a year | 3 weeks | Repay before the next renewal |
| TD-04 | Unsupported runtime | Growing security risk | WP3 | In progress |

TD-02 annoyed developers the most, but had low interest. TD-03 was rarely mentioned, yet two tired people ran a critical process by hand at the busiest time of the year. Writing down the interest changed the order of work.

### The pattern in the exceptions

After a year, seven of 19 exceptions concerned one rule: every service must use the standard relational database. All seven were search features. The board changed the standard to include an approved search engine, and the requests stopped.

## 8. Java/Spring Boot implementation perspective

Keep the exception register as data, and let the build check it:

```java
record ArchitectureException(String id, String rule, String owner, LocalDate ends) {

    enum Status { ACTIVE, EXPIRING, EXPIRED }

    Status statusOn(LocalDate today) {
        if (today.isAfter(ends)) {
            return Status.EXPIRED;
        }
        return today.isBefore(ends.minusDays(30)) ? Status.ACTIVE : Status.EXPIRING;
    }
}
```

An expired exception could fail a scheduled governance job and notify its owner. Be careful about failing *every* build: it might block an urgent security correction. A daily job with clear ownership is usually the better place.

In code, mark the departure where it occurs:

```java
// EXC-007: direct read allowed until the Policy API has cover history.
```

Anyone who finds the unusual code also finds the reason.

## 9. Azure/cloud implementation perspective

| Record | Cloud support |
|---|---|
| Exception | Azure Policy exemption with an expiry date |
| Temporary access | Privileged Identity Management, time-limited |
| Debt from ageing | Azure Advisor and Service Health retirement notices |
| Decision | ADR stored beside the infrastructure code |

Technical controls that expire are stronger than calendar reminders.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Record many or few decisions | Complete history against effort |
| Short or long exceptions | Pressure to finish against realistic time |
| Fixed share of time for debt, or planned items | Continuous progress against clear business cases |
| Public or limited register | Learning against sensitivity, especially for security gaps |

## 11. Common mistakes

- Writing ADRs after the project to satisfy an audit.
- Recording the decision without the rejected options.
- Granting exceptions without an owner.
- Calling every unattractive piece of code technical debt.
- Asking for "a refactoring sprint" without naming the benefit.
- Renewing exceptions automatically.

## 12. Best practices

- Write an ADR on the day of the decision, on one page.
- Give each exception a technical control that ends it.
- Express debt as interest and principal.
- Look for patterns every quarter.
- Publish closed exceptions too, since they show that the process works.

## 13. Interview questions

1. **How do you explain technical debt to business leaders?**
   Through its continuing cost: extra days per change, incidents, delay. I compare that with the cost of repair and recommend what to do, including leaving some of it alone.
2. **What do you include in an ADR?**
   Context, options, decision, consequences, and the condition for reviewing it. A reader should understand why it was reasonable at the time.
3. **How do you stop exceptions from becoming permanent?**
   An owner, an end date, a technical limit and a forced decision at the end. If the rule is wrong, change it.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. A formal, time-limited permission to depart from the architecture is a:
   A) Change Request  B) Dispensation  C) Principle  D) Transition Architecture
   **Answer: B.**
2. Why should dispensations be recorded and reviewed?
   A) To punish teams
   B) To make sure departures are visible, controlled and ended or reconsidered
   C) To increase the number of standards
   D) To avoid compliance reviews
   **Answer: B.**
3. **Scenario.** A project asks to extend its dispensation for the third time, giving the same reason as before. What is the best response?
   A) Approve, because there have been no incidents
   B) Refuse at once and stop the system
   C) Examine why conformance has not happened, then decide whether to fund the correction, change the standard or formally accept the departure
   D) Remove the end date
   **Best answer: C.**

## 15. Practical exercise

1. Write an ADR for a decision made more than a year ago. What can you no longer explain?
2. Find a permanent "temporary" solution, and write its exception record.
3. List five debt items with interest and principal.
4. Place them in the four-part grid, and choose one to repay.
5. Look for a pattern among recent exceptions.

**Check:** give your ADR to someone new. Can they say why the second-best option was rejected?

## 16. Summary and key takeaways

- Record the reason, not only the decision.
- Every exception needs an owner and an end.
- Debt matters in proportion to its interest.
- Repeated exceptions show which rule to change.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Enterprise Architecture Capability and Governance*
- [Architecture Decision Records](https://adr.github.io/)
- [Technical Debt, Martin Fowler](https://martinfowler.com/bliki/TechnicalDebt.html)
