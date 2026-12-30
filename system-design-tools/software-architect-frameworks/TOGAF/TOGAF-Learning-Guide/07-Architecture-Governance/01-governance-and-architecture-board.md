# Governance and the Architecture Board

[Module index](README.md) | Next: [Standards, compliance and contracts](02-standards-compliance-contracts.md)

## 1. Topic overview

Architecture governance is the practice of managing and controlling architectures across an enterprise. The **Architecture Board** is the group with authority to oversee it. This note covers its purpose, membership, way of working and links to risk and change management.

## 2. Why it matters

Architects seldom have direct authority over budgets or teams. Governance provides legitimate influence. Done well, it gives teams quick answers and protects them from conflicting demands. Done badly, it becomes the meeting everyone tries to avoid, and important decisions then happen somewhere else.

## 3. Key concepts

- **Authority:** the right to decide, given by the organization's leadership.
- **Accountability:** being answerable for the outcome.
- **Escalation:** passing a decision to a higher level when agreement is not possible.
- **Delegation:** letting others decide within set limits.
- **Governance and management:** governance decides *how decisions are made*. Management carries out the work.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Architecture Governance | The practice and orientation by which architectures are managed and controlled at an enterprise-wide level | [TOGAF] |
| Architecture Board | A cross-organization body responsible for oversight of the governance strategy's implementation | [TOGAF] |
| Architecture Governance Framework | The processes, content and structure used for governance | [TOGAF] |
| Architecture Review Board (ARB) | A common company name. It may mean the Architecture Board itself, or a working group that reviews designs | [Practice] |
| Design Authority | Another common name, often for one programme | [Practice] |

**Board or ARB?** In the exam, use *Architecture Board*. At work, ask what a body can actually decide, because names vary.

## 5. Detailed explanation

### Levels of governance

Architecture governance does not stand alone. TOGAF places it among **corporate**, **technology**, **IT** and **architecture** governance **[TOGAF]**. Each level sets limits for those below. For example, a corporate risk policy limits which exceptions an Architecture Board may approve.

### Characteristics of good governance

TOGAF refers to these qualities **[TOGAF]**:

| Quality | In practice |
|---|---|
| Discipline | Everyone follows the agreed process, including senior people |
| Transparency | Decisions and reasons are open to inspection |
| Independence | Conflicts of interest are avoided |
| Accountability | Each decision has a named owner |
| Responsibility | People act in the interest of the whole organization |
| Fairness | No group receives an unfair advantage |

### Governance processes

TOGAF's framework includes policy management, compliance, dispensation, monitoring and reporting, business control and environment management **[TOGAF]**. Most organizations begin with the first three.

### What the board does

Typical responsibilities:

- keep architectures consistent across areas
- set and update standards
- decide on significant departures
- encourage the use of shared components
- resolve conflicts between domains
- provide advice, and escalate where necessary

### Size and membership

TOGAF recommends a small permanent group, typically four or five people and no more than ten. Others join when their subject is discussed **[TOGAF]**.

| Role | Contribution |
|---|---|
| Chair | Focus, fairness and timely decisions |
| Business representatives | Value and operating impact |
| Domain architects | Consistency |
| Security and risk | Exposure and obligations |
| Operations | Ability to run the solution |
| Submitting team | Knowledge of the proposal |

A board made only of architects tends to discuss technology. Business members ask why.

### Risk and change

| Discipline | What the board does |
|---|---|
| **Risk management** | Sees significant architecture risks, and confirms that the right person has accepted them |
| **Change management** | Decides whether a change is maintenance or needs a new ADM cycle |

The board should not accept business risk on behalf of the business owner.

## 6. Architecture diagrams

```mermaid
flowchart TB
    EX["Executive sponsor"] -->|"authority"| AB["Architecture Board<br/>cross-domain, high-impact"]
    AB -->|"delegates"| DA["Domain architects<br/>decisions within a domain"]
    DA -->|"delegates"| TE["Delivery teams<br/>local, reversible"]
    TE -->|"asks for help"| DA
    DA -->|"escalates conflict"| AB
    AB -->|"escalates risk"| EX
    PL["Automated checks"] -.->|"evidence"| AB
    PL -.->|"feedback"| TE
```

Authority flows down and questions flow up. Most decisions should stay at the bottom.

## 7. Real-world enterprise example

### Meridian's board charter

| Subject | Agreement |
|---|---|
| **Purpose** | Decide matters that affect more than one domain, are hard to reverse, or need an exception |
| **Members** | COO's delegate (chair), Head of Claims, Head of Policy Operations, lead architect, security lead, platform lead |
| **Meeting** | Every two weeks, one hour, three items at most |
| **Papers** | Four pages or fewer, sent three working days before |
| **Decision** | By agreement. If none, the chair decides and records the objections |
| **Urgent matters** | Two members decide within two working days, and report at the next meeting |
| **Not covered** | Framework choice from the approved list, internal design, team structure |

The last row gives teams confidence. It was also the one most discussed when the charter was written.

### Two changes that improved the board

**Fewer items.** The first agenda had eleven. Decisions made after the first hour were poor, so the limit of three was introduced. This forced domain architects to decide more by themselves, which was the purpose of delegation.

**A business chair.** When the lead architect was both chair and expert, teams saw the board as a test set by IT. Under a business chair, discussions began with value and risk.

### Measuring the board

| Measure | First quarter | One year later |
|---|---|---|
| Average days from request to decision | 34 | 8 |
| Items decided without a meeting | 10% | 60% |
| Exceptions closed on time | 40% | 90% |
| Decisions later reversed | Not recorded | 5% |

A reversal rate of zero would be a warning, because it could mean that the board only approves what is already safe.

## 8. Java/Spring Boot implementation perspective

Useful evidence from Java projects for a board paper:

| Question | Evidence |
|---|---|
| Are module boundaries real? | Spring Modulith or ArchUnit result |
| Which versions are used? | Dependency report or software bill of materials |
| Is the API compatible? | Contract test result |
| How does it behave under load? | Load test report |
| What happens when a dependency fails? | Failure test |

The board needs the *conclusion and its confidence*, not the raw report. "The service accepts claims with Policy down, tested on 4 June" is enough. Link the details.

## 9. Azure/cloud implementation perspective

Cloud governance and architecture governance should share decisions:

| Board decision | Cloud control |
|---|---|
| Approved regions | Azure Policy at management group level |
| Standard services | Policy, service templates |
| Workload tier | Required tag, with matching backup and zone rules |
| Exception | Azure Policy exemption with an expiry date |

Azure Policy exemptions can carry an expiry date, so an exception can end by itself. Keep a reference to the board's decision in the exemption's description.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Advisory or deciding board | Easier to accept against real effect |
| Agreement or chair's decision | Shared support against speed |
| Many or few items reviewed | Control against flow |
| Permanent or rotating members | Consistency against wider involvement |
| One board or one per domain | A single view against local knowledge |

## 11. Common mistakes

- Reviewing everything.
- Having no business members.
- Making decisions without recording reasons.
- Letting senior people skip the process.
- Using the meeting to redesign the solution.
- Measuring success by the number of rejections.

## 12. Best practices

- Write a one-page charter, including what is *not* covered.
- Publish decisions within one day.
- Discuss disagreement before the meeting.
- Delegate with limits, and check samples afterwards.
- Review the board's own performance twice a year.

## 13. Interview questions

1. **How would you set up an Architecture Board?**
   Obtain a sponsor, agree which decisions need it, choose a small mixed membership, write a charter, start with real items and measure decision time.
2. **A senior executive wants to bypass the board. What do you do?**
   Understand the urgency, use the fast route, and make the risk visible. If the bypass becomes normal, raise it with the sponsor, since either the process or its authority needs repair.
3. **How do you avoid the "ivory tower"?**
   Include delivery and operations people, visit teams, accept evidence against a standard, and delegate most decisions.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which body oversees the implementation of the architecture governance strategy?
   A) Project Management Office
   B) Architecture Board
   C) Delivery team
   D) Vendor management
   **Answer: B.**
2. "Decisions and their reasons are open to inspection" describes which characteristic?
   A) Independence  B) Transparency  C) Fairness  D) Discipline
   **Answer: B.**
3. **Scenario.** A new Architecture Board has 18 permanent members, and most meetings end without a decision. What is the best recommendation?
   A) Hold longer meetings
   B) Reduce permanent membership to a small representative group, and invite others when needed
   C) Allow only architects to attend
   D) Make all decisions by email vote
   **Best answer: B.**

## 15. Practical exercise

1. List the last ten architecture decisions in your organization, and who made each.
2. Decide which truly needed a cross-domain group.
3. Write a one-page charter, including the *not covered* section.
4. Measure the time from question to answer for three recent items.
5. Name one standard that teams often question. Who could change it?

**Check:** show the charter to a delivery team. Can they predict whether their next decision needs the board?

## 16. Summary and key takeaways

- Governance decides how decisions are made.
- Keep the board small, mixed and focused.
- Delegate what is local and reversible.
- Measure speed and outcomes, not rejections.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Enterprise Architecture Capability and Governance*
- [The TOGAF Leader's Guide to Establishing and Evolving an EA Capability (G184)](https://publications.opengroup.org/guides/togaf/g184)
- [Azure Policy exemption structure](https://learn.microsoft.com/azure/governance/policy/concepts/exemption-structure)
