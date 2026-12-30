# Architecture Capability, Maturity and Operating Models

Previous: [Principles and vision](03-principles-and-vision.md) | [Module index](README.md) | Next: [TOGAF Framework Overview](../02-TOGAF-Framework-Overview/README.md)

## 1. Topic overview

This note covers how an organization becomes able to do architecture well: the capability it needs, how to assess it, and how to organize it. It includes the choice between centralized and decentralized architecture.

## 2. Why it matters

Many EA efforts fail through poor organization, not poor models. A central team with no link to delivery is ignored. Fully independent teams repeat each other's work. As an Enterprise Architect you may be asked to design this structure, not just work inside it.

## 3. Key concepts

Two different things are called an "operating model":

| Term | Question it answers |
|---|---|
| **Business operating model** | How much should business units share processes and data? |
| **EA operating model** | How is architecture work organized, and who decides what? |

The first should shape the second. Units that share little do not need heavy central architecture.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Architecture Capability / EA Capability | The organization's ability to do architecture: people, roles, processes, skills, tools and governance | [TOGAF] |
| Architecture Board | A cross-organization body that oversees the governance of architecture | [TOGAF] |
| Architecture Maturity Models | Guidance on assessing and improving architecture capability | [Series Guide] |
| Centralized, decentralized, federated EA | General terms for organizing the work | [Practice] |

Do not confuse the *Architecture Capability* (the ability to do architecture) with a *business capability* (something the business can do) or a *Capability Architecture* (a landscape level).

## 5. Detailed explanation

### Building an architecture capability

An architecture capability needs:

- **a purpose:** which decisions it supports
- **a mandate:** a sponsor and clear decision rights
- **people and skills**
- **a method:** a tailored ADM
- **governance:** a board and a route for exceptions
- **a repository** and suitable tools

TOGAF guidance describes four purposes that an EA capability can support **[Series Guide]**: *strategy*, *portfolio*, *project* and *solution delivery*. Decide which ones matter most to you. A team set up to review projects will struggle to advise on strategy.

### Maturity models

A maturity model describes stages of improvement. A well-known example is the US Department of Commerce's Architecture Capability Maturity Model (ACMM):

| Level | Name | What it looks like |
|---|---|---|
| 0 | None | No EA programme |
| 1 | Initial | Informal, dependent on individuals |
| 2 | Under development | Basic processes exist, used unevenly |
| 3 | Defined | Documented, communicated and generally used |
| 4 | Managed | Measured and part of normal planning |
| 5 | Measured | Continuously improved using evidence |

The descriptions are simplified. Level 5 is not always the right target, because each step costs money. Aim for the level your risk and complexity justify.

### Business operating models

Ross, Weill and Robertson describe four types, based on two choices: how standardized the processes are, and how integrated the data is. This is not part of TOGAF. **[Practice]**

| | Low integration | High integration |
|---|---|---|
| **High standardization** | **Replication:** same processes, separate data (a franchise) | **Unification:** same processes, shared data (a single global bank) |
| **Low standardization** | **Diversification:** independent businesses (a holding company) | **Coordination:** different processes, shared customers (a group cross-selling products) |

### Centralized, decentralized and federated

| Model | Works well when | Main risk |
|---|---|---|
| **Centralized** | Units share much, regulation is strict, or skills are scarce | Becomes a bottleneck, distant from delivery |
| **Decentralized** | Units are independent and speed matters most | Duplication and incompatible choices |
| **Federated** | Units differ but share some foundations | Unclear boundaries if decision rights are vague |

Many large organizations end up federated: a small centre owns the shared rules, and domain architects own the rest.

## 6. Architecture diagrams

```mermaid
flowchart TB
    SP["Executive sponsor"] --> AB["Architecture Board<br/>resolves cross-domain decisions and exceptions"]
    CE["Central EA team<br/>principles, shared standards, roadmap"] --> AB
    AB --> DP["Policy domain architect"]
    AB --> DC["Claims domain architect"]
    AB --> DN["Northway domain architect"]
    DP --> T1["Policy teams"]
    DC --> T2["Claims teams"]
    DN --> T3["Northway teams"]
    DP -.->|"proposals and evidence"| CE
    DC -.->|"proposals and evidence"| CE
    DN -.->|"proposals and evidence"| CE
```

## 7. Real-world enterprise example

Meridian began with a central team of three that reviewed every design. Reviews took five weeks, and teams began to describe large changes as minor ones to avoid them.

The business wanted shared customers but different motor and home processes, which matches **coordination**. So the team stopped trying to standardize everything and set these decision rights:

| Decision | Centre | Domain | Team |
|---|---|---|---|
| Customer identifier and ownership | **Decides** | Consulted | Informed |
| Approved cloud and identity platform | **Decides** | Consulted | Informed |
| Events published between domains | Consulted | **Decides** | Consulted |
| Service boundaries within a domain | Informed | **Decides** | Consulted |
| Frameworks from the approved list | | Informed | **Decides** |

Teams that used the standard platform skipped the review. The board then saw only exceptions and cross-domain changes, which was the work that needed it.

## 8. Java/Spring Boot implementation perspective

The operating model shows up in how you share code:

| Asset | Centralized style | Federated style |
|---|---|---|
| Spring Boot starter for logging and security | Mandatory, owned by the centre | Owned by a platform team, open to contributions |
| Dependency versions (Maven BOM) | One enforced version | Supported range with an upgrade deadline |
| Service template | Required | A recommended "paved road" |
| Shared domain model library | Often mandated | Avoid it, and share contracts instead |

A shared `Customer` library across services is a common mistake. It ties every release together and recreates the monolith's coupling.

## 9. Azure/cloud implementation perspective

Azure landing zones fit a federated model well:

- **Centre:** management groups, policy, identity and shared networking
- **Domains:** their own subscriptions within those limits
- **Teams:** resources and pipelines inside their subscription

This gives teams freedom within enforced boundaries, so fewer decisions need a meeting.

## 10. Architecture decisions and trade-offs

| Decision | Consider |
|---|---|
| Central or domain ownership of a standard | How many domains does a poor choice hurt? |
| Review before or after delivery | Before prevents costly errors. After is faster, but fixing problems costs more |
| Target maturity | The cost of the next level against the risk it removes |
| Who funds shared platforms | Central funding encourages adoption. Charging teams controls demand but can discourage use |

## 11. Common mistakes

- Copying another company's structure without its business context.
- Treating a maturity score as the goal.
- Creating a board without authority, or one that must approve everything.
- Saying "federated" without defining who decides what.
- Measuring the EA team by reviews completed.

## 12. Best practices

- Define decision rights before drawing an organization chart.
- Match EA structure to the business operating model.
- Make the standard route the easiest one.
- Assess maturity with delivery teams present, since they see what is really used.
- Improve the one or two weakest areas, not all of them together.

## 13. Interview questions

1. **Centralized or decentralized architecture: which is better?**
   It depends on how much the business units need to share. Explain the operating model first, then choose. Mention that federated is common, and only works with clear decision rights.
2. **Your review board is slowing delivery. How do you fix it?**
   Measure where time is lost. Limit reviews to high-impact or hard-to-reverse decisions, automate routine checks, pre-approve standard patterns and set a response time.
3. **How would you assess EA maturity?**
   Use a recognized model, gather evidence from delivery teams as well as architects, agree a target based on need, and choose a few improvements.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which phase is mainly concerned with establishing the organization's architecture capability?
   A) Preliminary  B) Phase A  C) Phase D  D) Phase H
   **Answer: A.**
2. What is the main reason to use an architecture maturity model?
   A) To certify individual architects
   B) To assess current practice and guide improvement
   C) To select software products
   D) To replace governance
   **Answer: B.**

## 15. Practical exercise

1. Place your organization in the business operating model grid. Give one piece of evidence.
2. Describe its architecture structure as centralized, decentralized or federated.
3. Do the two fit? Write one sentence explaining why.
4. Build a five-row decision-rights table like Meridian's.

**Check:** ask two colleagues to fill in the same table separately. Each difference shows a decision right that is unclear today.

## 16. Summary and key takeaways

- Architecture is an organizational capability, not only a set of models.
- Maturity is a means to an end, and the highest level is not always right.
- The business operating model should shape the EA operating model.
- Clear decision rights matter more than the chosen structure.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Enterprise Architecture Capability and Governance*
- [The TOGAF Leader's Guide to Establishing and Evolving an EA Capability (G184)](https://publications.opengroup.org/guides/togaf/g184)
- [TOGAF Series Guide: Architecture Maturity Models (G203)](https://publications.opengroup.org/guides/togaf/g203)
- Ross, Weill and Robertson, *Enterprise Architecture as Strategy* (Harvard Business School Press, 2006)
