# Key Deliverables

Previous: [Content framework and metamodel](02-content-framework-and-metamodel.md) | [Module index](README.md) | Next: [Worked document set](04-worked-document-set.md)

## 1. Topic overview

This note explains the documents an architect uses most: the Architecture Definition Document, Architecture Requirements Specification, Architecture Roadmap and Architecture Contract. It also shows which of them a Solution Architect usually produces.

## 2. Why it matters

These documents carry decisions between people who may never meet. A good one lets a new team understand what was decided, and why. A poor one is long, unread and wrong within months. Knowing the *purpose* of each keeps them short.

## 3. Key concepts

| Document | Question it answers |
|---|---|
| **Architecture Vision** | Why are we doing this, and what will it look like? |
| **Statement of Architecture Work** | What architecture work have we agreed to do? |
| **Architecture Definition Document (ADD)** | What is the architecture, and why? |
| **Architecture Requirements Specification (ARS)** | What must be measurably true? |
| **Architecture Roadmap** | In what order will it change? |
| **Implementation and Migration Plan** | Who does what, when and at what cost? |
| **Architecture Contract** | What have both sides promised? |
| **Compliance Assessment** | Does the result match? |

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Architecture Definition Document | Holds the core artifacts created in a project, across all domains and states | [TOGAF] |
| Architecture Requirements Specification | Quantitative statements of what an implementation must do to comply | [TOGAF] |
| Architecture Contract | Joint agreement between development partners and sponsors on deliverables, quality and fitness for purpose | [TOGAF] |
| Architecture Decision Record (ADR) | A short record of one decision | [Practice] |
| Solution Architecture Document, High-Level Design | Common company names for documents similar to an ADD | [Practice] |

## 5. Detailed explanation

### ADD and ARS work as a pair

| | ADD | ARS |
|---|---|---|
| Nature | Qualitative | Quantitative |
| Shows | The architects' intention | The criteria for compliance |
| Reader | Anyone who needs to understand | Anyone who must build or test |
| Example | "Claims receives cover data through events, because..." | "Cover changes reach Claims within 60 seconds" |

### Architecture Definition Document

Typical contents:

1. Scope
2. Goals, objectives and constraints
3. Architecture principles that apply
4. Baseline architecture
5. Target architecture for each domain
6. Rationale for the approach
7. Gap analysis
8. Impact assessment
9. Transition Architectures, if any
10. References to artifacts in the repository

It covers the baseline, the target and the states between. It grows through Phases A to F, so it is normal for early versions to be incomplete.

### Architecture Requirements Specification

Typical contents:

1. Success measures
2. Architecture requirements
3. Service contracts, for business and applications
4. Implementation guidelines, specifications and standards
5. Interoperability requirements
6. IT service management requirements
7. Constraints
8. Assumptions

### Architecture Roadmap

Typical contents are the work packages with their value and dependencies, the Transition Architectures, and recommendations for implementation. [Phase F](../03-Architecture-Development-Method/Phase-F-Migration-Planning/README.md) has an example.

### Architecture Contract

TOGAF describes contracts for two situations:

| Contract with | Focus |
|---|---|
| **Design and development partners** | Scope, conformance, process, measures and deliverables |
| **Business users** | Service expected, adoption, business measures and timing |

Contents typically include the scope, applicable principles and requirements, conformance rules, roles, measures, and timing.

### Which phase creates what?

| Deliverable | Started | Finalized |
|---|---|---|
| Architecture Vision | A | A |
| Statement of Architecture Work | A | A |
| ADD | A, in outline | F |
| ARS | B | F |
| Architecture Roadmap | B, as candidate components | F |
| Implementation and Migration Plan | E | F |
| Architecture Contract | G | G |
| Compliance Assessment | G | G |

### What a Solution Architect should produce

For one solution within existing enterprise standards **[Practice]**:

| Document | Usual size |
|---|---|
| Solution definition, which is a small ADD | 5 to 15 pages |
| Measurable requirements | 1 to 3 pages |
| ADRs | 1 page each |
| Contract or agreed boundaries | 1 to 2 pages |
| Review checklist, completed | 1 page |

## 6. Architecture diagrams

```mermaid
flowchart LR
    V["Architecture<br/>Vision"] --> D["Architecture<br/>Definition Document"]
    V --> R["Architecture Requirements<br/>Specification"]
    D <--> R
    D --> M["Architecture<br/>Roadmap"]
    M --> P["Implementation and<br/>Migration Plan"]
    R --> C["Architecture<br/>Contract"]
    P --> C
    C --> A["Compliance<br/>Assessment"]
    R --> A
```

The path from ARS to Compliance Assessment shows why requirements need numbers: without them, a reviewer has only an opinion.

## 7. Real-world enterprise example

Meridian's early solution designs followed a 60-page template with 40 headings. Teams filled in each one, often with "not applicable".

The architects interviewed the readers:

| Reader | What they really used |
|---|---|
| Board members | Decisions, risks and cost |
| Developers | Diagrams, contracts and constraints |
| Testers | Measurable requirements |
| Operations | Dependencies, recovery and contacts |

The new template had eight headings, and each named its reader. Any section with no content was removed. Two rules applied:

- a decision with lasting effect goes into an ADR
- anything that can be generated from code is linked, not copied

Reviews improved because the important choices were no longer hidden on page 43. The result is shown in the [worked document set](04-worked-document-set.md).

## 8. Java/Spring Boot implementation perspective

Keep documents near what they describe:

```text
claims-service/
  docs/
    architecture.md          solution definition
    requirements.md          measurable requirements
    decisions/
      0018-async-cover-check.md
  src/
```

| Content | Best source |
|---|---|
| REST contract | OpenAPI generated from code, or the reverse |
| Module structure | Diagrams generated by Spring Modulith |
| Dependencies | Build file and software bill of materials |
| Reasons for a decision | Written by a person, in an ADR |

Tools can generate *what* exists, but not *why*. Spend your writing time on the reasons.

## 9. Azure/cloud implementation perspective

| Document section | Evidence to link |
|---|---|
| Technology architecture | Bicep or Terraform repository |
| Security requirements | Azure Policy assignment and compliance |
| Availability requirement | Service level dashboard |
| Cost | Cost view filtered by tag |
| Recovery | Report of the latest test |

Link to a dashboard instead of pasting a screenshot, which is out of date immediately.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| One ADD or several | A single picture against ownership by each domain |
| Word processor or text files with code | Easy for business reviewers against version control with the code |
| Fixed template or flexible | Easy to compare against suited to the work |
| Formal contract or light agreement | Clear accountability against trust and speed |

For external suppliers, prefer the formal contract. Within one company, a page agreed by both sides is often enough. **[Practice]**

## 11. Common mistakes

- Mixing measurable requirements into long text.
- Writing the ADD after building, to satisfy a review.
- Describing the solution without the alternatives that were rejected.
- Copying diagrams that will soon change.
- Writing a contract that places duties on only one side.
- Confusing the roadmap with the project plan.

## 12. Best practices

- Put decisions, risks and requested approvals on the first page.
- Name the reader of each section.
- Give every requirement an identifier and a way to verify it.
- Show the status, owner and review date.
- Delete empty sections.

## 13. Interview questions

1. **What do you put in an architecture document?**
   The problem, scope, main decisions with reasons, important views, measurable requirements, risks and open questions. I leave out what the code already shows.
2. **How do an ADD and an ADR differ?**
   An ADD describes the whole architecture at a point in time. An ADR records one decision and remains as history. The ADD should refer to its ADRs.
3. **How do you stop documents from going out of date?**
   Write less, generate facts, keep text with the code, and check it during reviews. An untrue document is worse than none.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which document gives a quantitative view of what an implementation must do to comply?
   A) Architecture Definition Document
   B) Architecture Requirements Specification
   C) Architecture Vision
   D) Communications Plan
   **Answer: B.**
2. The ADD covers:
   A) Only the target technology
   B) All four domains, and the baseline, target and any transition states
   C) Only decisions made in Phase A
   D) Project staffing
   **Answer: B.**
3. **Scenario.** A supplier claims that its solution conforms to the architecture. The ADD describes the intention clearly, but there are no measurable criteria, and the parties disagree. What should have prevented this?
   A) A longer Architecture Vision
   B) An Architecture Requirements Specification, referred to in the Architecture Contract
   C) More diagrams in the ADD
   D) A larger Architecture Board
   **Best answer: B.**

## 15. Practical exercise

1. Take an existing design document and mark every *decision* in it.
2. Count the pages before the first one.
3. Move measurable statements into a separate table, with a verification method for each.
4. Rewrite the document in at most eight sections.
5. Ask a developer and a manager to find one answer each. Time them.

**Check:** if you find fewer than three decisions, the document describes a system but not an architecture.

## 16. Summary and key takeaways

- The ADD explains, and the ARS measures.
- The roadmap gives order and purpose, while the plan gives dates and people.
- A contract binds both sides.
- Write for the reader and the decision, not for the template.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*, on deliverables
- [Architecture Project Management (G188)](https://publications.opengroup.org/guides/togaf/g188)
- [Architecture Decision Records](https://adr.github.io/)
- [arc42 documentation template](https://arc42.org/)
