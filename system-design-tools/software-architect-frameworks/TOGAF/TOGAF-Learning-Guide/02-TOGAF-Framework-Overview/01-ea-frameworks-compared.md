# Enterprise Architecture Frameworks Compared

[Module index](README.md) | Next: [TOGAF structure and evolution](02-togaf-structure-and-evolution.md)

## 1. Topic overview

An EA framework gives you a tested starting point: a method, a way to classify content, a common vocabulary, or a mix of these. This note compares the main ones and introduces TOGAF's place among them.

## 2. Why it matters

Frameworks are often compared as if they were competitors. Many solve different problems and can be combined. Knowing which problem each one solves helps you choose, and prevents arguments such as "TOGAF or ArchiMate?", which compares a method with a notation.

## 3. Key concepts

| Type | Provides | Examples |
|---|---|---|
| **Method** | Steps for developing and governing architecture | TOGAF ADM |
| **Classification** | A structure for organizing descriptions | Zachman Framework |
| **Government or defence framework** | Prescribed views and reference models | FEAF, DoDAF |
| **Modelling language** | Symbols and rules for diagrams | ArchiMate, UML |
| **Visualization approach** | Levels for describing software | C4 model |
| **Delivery framework** | How to organize delivery at scale | SAFe |

Only the first three are normally called EA frameworks.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Architecture Framework | A structure for developing, implementing and sustaining architectures | [TOGAF] |
| TOGAF | The Open Group's Enterprise Architecture framework. The name came from "The Open Group Architecture Framework" | [TOGAF] |
| ADM | The method at the core of TOGAF | [TOGAF] |
| Tailoring | Adapting the framework to the organization | [TOGAF] |

## 5. Detailed explanation

### The main frameworks

| | TOGAF | Zachman | FEAF | DoDAF |
|---|---|---|---|---|
| **Origin** | The Open Group | John Zachman | US federal government | US Department of Defense |
| **Main strength** | A complete, adaptable method | A thorough classification of descriptions | Shared reference models across agencies | Detailed views for complex defence systems |
| **Gives a process?** | Yes, the ADM | No | Partly | A development process, focused on views |
| **Typical use** | Any industry | Checking completeness | US government | Defence and its suppliers |
| **Main limitation** | Needs tailoring, and can be over-applied | Does not say how to do the work | Built around one government's needs | Heavy for commercial use |

Zachman organizes descriptions by six questions (*what, how, where, who, when, why*) and by the perspectives of different audiences.

### What TOGAF gives you

- a **method** (the ADM)
- **techniques** such as gap analysis and stakeholder management
- a **structure for content**
- guidance on **governance and capability**
- a widely shared **vocabulary**

### What TOGAF does not give you

- a finished architecture for your industry
- a required notation
- detailed software design guidance
- a delivery method, though it can work with several

### Combining them

A practical combination **[Practice]**: the ADM for the process, ArchiMate for enterprise models, C4 for software, ADRs for decisions and Agile methods for delivery.

## 6. Architecture diagrams

```mermaid
flowchart LR
    M["TOGAF ADM<br/>how we work"] --> E["ArchiMate<br/>enterprise models"]
    M --> C["C4<br/>software structure"]
    M --> D["ADRs<br/>why we decided"]
    E --> R["Architecture Repository"]
    C --> R
    D --> R
    R --> G["Governance<br/>and delivery"]
```

## 7. Real-world enterprise example

Meridian debated which framework to adopt. Instead of comparing features, the team listed its problems:

| Problem | Chosen answer |
|---|---|
| No agreed way to go from goal to roadmap | A light version of the TOGAF ADM |
| Diagrams mean different things to different teams | ArchiMate for the landscape, C4 for solutions |
| Nobody remembers why decisions were made | ADRs |
| Unsure whether anything is missing | Zachman's six questions as an occasional checklist |

They published this as a four-page guide. Teams never needed to study a framework to follow it.

## 8. Java/Spring Boot implementation perspective

A comparison from your own field helps. TOGAF is closer to **Spring** than to an application: it gives structure and extension points, and you use the parts you need. You would not add every Spring module to one service. Likewise, you should not produce every TOGAF artifact for one project.

The analogy has a limit. Spring's rules are enforced at runtime, while TOGAF's depend on people agreeing to follow them.

## 9. Azure/cloud implementation perspective

Microsoft publishes guidance that complements TOGAF:

| Guidance | Purpose | Relationship to TOGAF |
|---|---|---|
| Cloud Adoption Framework for Azure | Planning and running cloud adoption | Detailed input for Technology Architecture and migration planning |
| Azure Well-Architected Framework | Assessing one workload's quality | Useful for solution reviews and compliance |

Neither replaces EA. They assume you already know which business outcome you want.

## 10. Architecture decisions and trade-offs

| Decision | Benefit | Cost |
|---|---|---|
| Adopt a known framework | Shared vocabulary, easier hiring and training | Learning and tailoring effort |
| Create your own | Exact fit | Hard to maintain, and new staff do not know it |
| Combine several | Best tool for each problem | Confusion unless you explain how they fit |
| Use none | No overhead | Every project invents its own approach |

## 11. Common mistakes

- Comparing a method (TOGAF) with a notation (ArchiMate, UML) as alternatives.
- Adopting a full framework before identifying a problem.
- Announcing "we are adopting TOGAF" to delivery teams, who hear "more documents".
- Assuming certification proves the practice is effective.

## 12. Best practices

- Start with problems, then choose.
- Write a short tailoring guide: what you use, skip and rename.
- Use everyday words with stakeholders, and framework terms among architects.
- Review the tailoring after two or three real projects.

## 13. Interview questions

1. **Why choose TOGAF over Zachman?**
   They answer different needs. TOGAF gives a process, and Zachman gives a classification. You can use Zachman's questions to check the completeness of work done with the ADM.
2. **Is TOGAF too heavy for a modern organization?**
   It is when applied in full without tailoring, which it does not ask for. Describe the small subset you would use and why.
3. **What does TOGAF lack?**
   Detailed software design guidance, a required notation and ready-made industry architectures. Say what you would combine with it.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which statement best describes TOGAF?
   A) A modelling language for enterprise diagrams
   B) A framework for developing and governing Enterprise Architecture
   C) A project management method
   D) A software development life cycle
   **Answer: B.**
2. An organization already uses its own project management method. TOGAF should be:
   A) Rejected, because the two conflict
   B) Used to replace that method
   C) Tailored to work alongside it
   D) Applied without any change
   **Answer: C.**

## 15. Practical exercise

1. List your organization's three most painful architecture problems.
2. For each, decide whether you need a method, a classification, a notation or a decision record.
3. Draft a one-page tailoring guide with the headings *Use*, *Skip* and *Rename*.

**Check:** every item under *Use* should link to one of the three problems.

## 16. Summary and key takeaways

- Frameworks differ in kind, not only in quality.
- TOGAF's main strength is its method.
- TOGAF, ArchiMate, C4 and ADRs can work together.
- Tailoring is expected, not a compromise.

## 17. Further reading and official references

- [TOGAF overview, The Open Group](https://www.opengroup.org/togaf)
- [ArchiMate overview, The Open Group](https://www.opengroup.org/archimate-forum/archimate-overview)
- [Zachman International](https://zachman-feac.com/)
- [C4 model](https://c4model.com/)
- [Cloud Adoption Framework for Azure](https://learn.microsoft.com/azure/cloud-adoption-framework/)
- [Azure Well-Architected Framework](https://learn.microsoft.com/azure/well-architected/)
