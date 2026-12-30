# Preliminary Phase

[ADM overview](../README.md) | Next: [Phase A: Architecture Vision](../Phase-A-Architecture-Vision/README.md)

## 1. Topic overview

The Preliminary Phase prepares the organization to do architecture. It decides who does the work, with what authority, by which principles and with what version of the method.

## 2. Why it matters

Skipping this phase causes problems that look like something else later: reviews that teams ignore, endless scope debates and targets nobody funds. The usual root cause is that nobody agreed what architecture was allowed to decide.

It is not repeated for every project. You do it when establishing the capability, then revisit it when the organization, its strategy or its governance changes.

## 3. Key concepts

- **Mandate:** the authority to influence decisions, given by a named sponsor.
- **Footprint:** which parts of the enterprise are core, affected or outside.
- **Tailoring:** choosing which parts of TOGAF to use, and what to call them.
- **Integration:** fitting architecture into existing portfolio, project and operations processes.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Organizational Model for Enterprise Architecture | Scope, roles, responsibilities, budget and governance of the architecture practice | [TOGAF] |
| Tailored Architecture Framework | The method, content and tools adapted for this organization | [TOGAF] |
| Request for Architecture Work | A sponsor's document that triggers an architecture cycle | [TOGAF] |
| Architecture Governance Framework | How architecture decisions are controlled | [TOGAF] |

## 5. Detailed explanation

### Objectives

1. Determine the Architecture Capability the organization wants.
2. Establish that capability.

### Activities

1. Define which organizational units are affected.
2. Confirm governance and supporting frameworks.
3. Define and establish the architecture team.
4. Identify and establish architecture principles.
5. Tailor TOGAF and any other frameworks.
6. Plan tools and techniques.

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Board and business strategy | Organizational Model for Enterprise Architecture |
| Existing governance and legal frameworks | Architecture Governance Framework |
| Existing methods for projects, portfolio and operations | Tailored Architecture Framework, including principles |
| Current architecture capability and assets | Initial Architecture Repository |
| Partnership and contract agreements | Restated business principles, goals and drivers |
| | Request for Architecture Work, where appropriate |

### Key stakeholders

| Stakeholder | What they need |
|---|---|
| Executive sponsor | Confidence that this will improve decisions |
| CIO or CTO | Clear authority and cost |
| Finance and portfolio office | Architecture input at the right funding points |
| Delivery leaders | Assurance of no needless delay |
| Security, risk and compliance | Their controls built in, not added later |

### Artifacts

The standard associates this phase mainly with the **Principles catalog**. **[Practice]** A decision-rights table and a one-page tailoring guide are also valuable.

### Decisions made

- What architecture may decide, and what it only advises on
- Who sits on the Architecture Board
- The first set of principles
- Which parts of TOGAF to use

### Questions to ask

1. Which decisions have gone wrong because nobody saw the whole picture?
2. Who can stop or redirect funding, and will they support this?
3. Which existing meetings can we use instead of creating new ones?
4. What have people here disliked about architecture before?
5. What would prove within six months that this was worthwhile?

## 6. Architecture diagrams

```mermaid
flowchart TB
    S["Strategy and drivers"] --> D1{"What should architecture<br/>be able to decide?"}
    G["Existing governance"] --> D1
    D1 --> O["Organizational model<br/>and decision rights"]
    D1 --> F["Tailored framework"]
    D1 --> P["Principles"]
    O --> R["Ready for Phase A"]
    F --> R
    P --> R
    RW["Request for<br/>Architecture Work"] --> R
```

## 7. Real-world enterprise example

Meridian's CIO sponsored a small architecture team after an audit found unsupported software in critical systems.

| Topic | Decision |
|---|---|
| Sponsor | CIO, with the COO as business co-sponsor |
| Footprint | Core: Policy, Claims. Affected: Sales, Finance, Northway |
| Board | Six people, half from the business, every two weeks |
| Governance fit | Architecture input added to the existing funding meeting |
| Tailoring | Four main documents. Other artifacts only when a decision needs them |
| Principles | The three in [Principles and vision](../../01-Enterprise-Architecture-Fundamentals/03-principles-and-vision.md) |

The COO's involvement mattered most. Consolidating motor products would change how Northway worked, and the CIO could not decide that alone.

## 8. Java/Spring Boot implementation perspective

As a Java Solution Architect, you can contribute evidence:

- **An inventory:** Java versions, Spring Boot versions, application servers and support dates.
- **Existing standards:** what the parent POM, BOM, starters and templates already enforce.
- **Principle candidates:** problems that recur in reviews, such as shared schemas.
- **A reality check:** which proposed rules teams could adopt this quarter.

Parent POMs are often the most effective architecture governance a company has, although nobody calls them that.

## 9. Azure/cloud implementation perspective

Before the first workload, agree:

- who owns the tenant, management groups and landing zones
- which regions and data residency rules apply
- who can approve a new Azure service
- how cost is assigned to business areas

These are organizational decisions. Changing them after dozens of workloads exist is slow and expensive.

## 10. Architecture decisions and trade-offs

| Decision | Benefit | Cost |
|---|---|---|
| Strong mandate from the start | Consistent decisions | Resistance if value is not yet proven |
| Earn the mandate through one success | Trust | Slower, and depends on choosing well |
| Join existing governance | Low overhead | Architecture may get little attention |
| Create a new board | Clear focus | One more meeting, and possible delay |
| Buy an EA tool now | Structured repository | Money and effort before needs are known |

For a new practice, joining existing governance and starting with simple tools is usually safer. **[Practice]**

## 11. Common mistakes

- Spending months on the framework before helping with any decision.
- Having only an IT sponsor when the change affects business operations.
- Buying a modelling tool first.
- Copying the full TOGAF document list into the company's process.
- Repeating the whole phase for every project.

## 12. Best practices

- Agree on decision rights first.
- Keep the first version small and set a review date.
- Reuse existing meetings, tools and templates.
- Run one real piece of work through the process, then adjust it.
- Tell delivery teams what will *not* need review.

## 13. Interview questions

1. **You are the first Enterprise Architect in a company. Where do you start?**
   Find a sponsor and an important pending decision. Agree a small mandate, help with that decision, then formalize what worked.
2. **How would you tailor TOGAF?**
   Keep the logic of the phases, reduce the documents to those that support decisions, use local terms and connect to existing governance.
3. **How do you react when the mandate is unclear?**
   Make it visible: list recent decisions, show who made them, and ask the sponsor to confirm the rights for each type.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. What is the main concern of the Preliminary Phase?
   A) Designing the target business processes
   B) Preparing the organization's architecture capability
   C) Creating the migration plan
   D) Reviewing project compliance
   **Answer: B.**
2. Which output describes how TOGAF has been adapted?
   A) Architecture Contract
   B) Tailored Architecture Framework
   C) Architecture Roadmap
   D) Capability Assessment
   **Answer: B.**
3. **Scenario.** A new architecture team has an enthusiastic CIO. Business units say they were not consulted and will not follow its principles. What is the best next step?
   A) Ask the CIO to make compliance mandatory
   B) Begin Phase B to demonstrate value
   C) Revisit sponsorship, scope and principles with business leaders
   D) Buy a tool so that everyone can see the models
   **Best answer: C.** The mandate is weak, which is a Preliminary matter. B may help credibility but leaves the cause unresolved. A creates formal compliance without support. D does not address the problem.

## 15. Practical exercise

For your own organization or Meridian, write on two pages:

1. a sponsor and the reason they would care
2. core, affected and excluded units
3. a six-row decision-rights table
4. four principles, using all four parts
5. *Use / Skip / Rename* tailoring

**Check:** give it to a delivery lead. Can they tell which of their next three decisions need architecture involvement?

## 16. Summary and key takeaways

- This phase prepares the organization, not a solution.
- Mandate and decision rights matter more than documents.
- Tailoring is expected.
- Start small, prove value and then extend.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Preliminary Phase
- [The TOGAF Leader's Guide to Establishing and Evolving an EA Capability (G184)](https://publications.opengroup.org/guides/togaf/g184)
- This guide: [Capability, maturity and operating models](../../01-Enterprise-Architecture-Fundamentals/04-capability-maturity-operating-models.md)
