# Architecture Scopes and Roles

Previous: [What EA is](01-what-is-enterprise-architecture.md) | [Module index](README.md) | Next: [Principles and vision](03-principles-and-vision.md)

## 1. Topic overview

This note separates Enterprise, Solution and Software Architecture, and the roles of Enterprise, Solution and Technical Architect. It also shows how they work together.

## 2. Why it matters

Confusion about scope causes two common failures: enterprise architects who dictate class-level design, and solution architects who make enterprise commitments without knowing it. For your career, it also shows which skills you already have and which you need to build.

## 3. Key concepts

- **Scope** is how much of the organization a decision affects.
- **Decision rights** are who may make a decision, and who must be consulted.
- **Constraint and feedback:** the wider scope constrains the narrower one, and the narrower one reports back what works.
- **A role is not a job title.** One person may fill several roles.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Strategic Architecture | Long-term, summary view across the enterprise | [TOGAF] |
| Segment Architecture | A more detailed view of one area, such as a business unit or programme | [TOGAF] |
| Capability Architecture | A detailed view of how a specific capability increment will be delivered | [TOGAF] |
| Solution Architecture | A description of a discrete, focused business operation and how IT supports it. It typically applies to one project | [TOGAF] |
| Software Architecture | The structure of a software system | [Practice] |
| Technical Architect | Title varies by company, usually platform and infrastructure depth | [Practice] |

The first three are levels of the *Architecture Landscape*. They are not job grades.

## 5. Detailed explanation

### The three scopes

| | Enterprise | Solution | Software |
|---|---|---|---|
| **Covers** | Many systems and business areas | One business problem, often several systems | One system or service |
| **Asks** | What should change, and in what order? | How do these parts solve this problem? | How is this code structured to last? |
| **Horizon** | Years | The programme and early operation | Continuous |
| **Main risks** | Wrong investment, duplication | Poor integration, unmet quality needs | Poor maintainability or performance |
| **Outputs** | Target architecture, roadmap, standards | Solution design, integration design, ADRs | Module structure, code patterns, ADRs |

### The three roles

| | Enterprise Architect | Solution Architect | Technical Architect |
|---|---|---|---|
| **Depth and breadth** | Broad, selectively deep | Balanced | Deep in a technology area |
| **Main partners** | Executives, portfolio, finance | Product owners, delivery teams | Engineers, operations, security |
| **Typical decision** | Consolidate two policy platforms | Use events between policy and billing | AKS node pools and network design |
| **Measured by** | Portfolio outcomes | Solution success | Technical quality and stability |

### Who decides?

Ask two questions **[Practice]**:

1. **Who is affected if this is wrong?** One team, one programme, or many business areas?
2. **How hard is it to reverse?**

Decisions that affect few people and are easy to reverse belong with the team. Decisions that affect many and are hard to reverse need enterprise involvement.

## 6. Architecture diagrams

```mermaid
flowchart TB
    EA["Enterprise Architecture<br/>capabilities, standards, roadmap"]
    SA["Solution Architecture<br/>systems and integration for one problem"]
    SW["Software Architecture<br/>structure inside one system"]
    EA -->|"direction and constraints"| SA
    SA -->|"boundaries and quality needs"| SW
    SW -->|"what works, what costs too much"| SA
    SA -->|"exceptions, reusable solutions"| EA
```

The upward arrows are often missing in practice. Without them, standards lose touch with reality.

## 7. Real-world enterprise example

Meridian must stop exchanging nightly files between PolicyCore and BillingHub.

| Decision | Owner | Reason |
|---|---|---|
| Billing remains a vendor package | Enterprise | A portfolio investment choice |
| Applications share data through events or APIs, not files | Enterprise | Affects every system |
| Publish `PolicyIssued` and `PolicyCancelled` events | Solution | Specific to this integration |
| Handle duplicates in the billing adapter | Solution | Needed for this flow to be correct |
| Package structure of the adapter | Software (team) | Local and reversible |
| Size and network of the messaging platform | Technical | Platform expertise |

## 8. Java/Spring Boot implementation perspective

One event shows all three levels:

```java
// Software level: the team owns this shape and its tests.
public record PolicyIssued(
        UUID eventId,          // Solution level: consumers use it to ignore duplicates
        String policyNumber,   // Enterprise level: one agreed business identifier
        Instant occurredAt) {}
```

- The **enterprise** level defines what a policy number is and which system creates it.
- The **solution** level defines delivery guarantees between the systems.
- The **software** level decides how the event is produced and tested.

If you have ever needed three meetings to agree what "customer ID" means, you were doing enterprise work.

## 9. Azure/cloud implementation perspective

| Level | Typical Azure decisions |
|---|---|
| Enterprise | Landing zone design, approved regions, identity model, which services are standard |
| Solution | Service Bus or Event Hubs for this flow, AKS or App Service for this workload |
| Technical | Node pool sizing, private endpoints, scaling rules |
| Software | Retry behaviour, health probes, configuration handling |

## 10. Architecture decisions and trade-offs

| Decision | Benefit | Cost |
|---|---|---|
| Enterprise architects also work on solutions | Stay realistic and credible | Less time for strategy |
| Strictly separate roles | Clear accountability | Distance from delivery |
| Solution architects report to delivery | Close to the work | Standards may be bypassed under pressure |
| Solution architects report to EA | Consistency | Can appear as external control |

A common compromise is to keep solution architects in delivery and connect them to EA through a shared architecture community. **[Practice]**

## 11. Common mistakes

- Treating Enterprise Architect as simply the next grade after Solution Architect. The work is different, not just larger.
- Enterprise architects choosing libraries for teams.
- Solution architects selecting a new database or broker without checking existing standards.
- Drawing one very detailed diagram for all audiences.
- Assuming technical depth stops mattering. It protects you from unrealistic plans.

## 12. Best practices

- Write down decision rights and keep them to one page.
- Push each decision to the lowest level that can own its consequences.
- Create a clear route for challenging a standard.
- Keep some contact with delivery, such as reviews or pairing on a difficult integration.

## 13. Interview questions

1. **What is the difference between a Solution Architect and an Enterprise Architect?**
   A Solution Architect is accountable for one solution meeting its need. An Enterprise Architect is accountable for the set of solutions making sense together over time. Give an example where the best local choice was wrong for the enterprise.
2. **A team wants MongoDB, but the standard is PostgreSQL. What do you do?**
   Ask which requirement PostgreSQL cannot meet. If the need is real, grant a recorded exception with an owner and review date. If it recurs, reconsider the standard. If it is preference, keep the standard and explain why.
3. **Why do you want to move into EA?**
   Point to moments when you worked beyond your solution: resolving data ownership, preventing duplication, or influencing a roadmap.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which Architecture Landscape level gives a long-term summary view of the entire enterprise?
   A) Capability  B) Segment  C) Strategic  D) Solution
   **Answer: C.**
2. A programme needs an operating-level description of how one capability increment will be delivered. Which level fits best?
   A) Strategic  B) Capability  C) Foundation  D) Common Systems
   **Answer: B.** C and D belong to the Architecture Continuum, not to these landscape levels.

## 15. Practical exercise

List ten decisions from your last project. For each, record:

1. who made it
2. who was affected
3. how hard it would be to reverse
4. who *should* have made it

**Check:** look for at least one enterprise-level decision made without anyone noticing. Shared identifiers, integration styles and data stores are good places to look.

## 16. Summary and key takeaways

- The scopes differ in the questions they ask, not only in size.
- Impact and reversibility show who should decide.
- Direction flows down and evidence flows up. Both are needed.
- Moving to EA means adding business, financial and influencing skills to your technical base.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Applying the ADM* for architecture levels
- [TOGAF Series Guide: Architecture Roles and Skills (G249)](https://publications.opengroup.org/guides/togaf/g249)
- Gregor Hohpe, *The Software Architect Elevator* (O'Reilly, 2020)
