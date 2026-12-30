# TOGAF Learning Guide for a Java Solution Architect

A structured path from Java Solution Architect to Enterprise Architect, based on the **TOGAF® Standard, 10th Edition**.

**Start here:** [Learning Roadmap](00-Learning-Roadmap/README.md)

## The idea in one picture

The Architecture Development Method (ADM) is the core of TOGAF. Most of this guide either explains a phase, or explains something a phase uses or produces.

```mermaid
flowchart TB
    P["Preliminary Phase"] --> A["A: Architecture Vision"]
    A --> B["B: Business Architecture"]
    B --> C["C: Information Systems Architectures<br/>(Data and Application)"]
    C --> D["D: Technology Architecture"]
    D --> E["E: Opportunities and Solutions"]
    E --> F["F: Migration Planning"]
    F --> G["G: Implementation Governance"]
    G --> H["H: Architecture Change Management"]
    H -->|"new cycle"| A
    RM(("Requirements<br/>Management"))
    RM <--> A
    RM <--> B
    RM <--> C
    RM <--> D
    RM <--> E
    RM <--> F
    RM <--> G
    RM <--> H
```

The arrows show the usual order, not a waterfall. The ADM is iterative: you can repeat a phase, loop across several, or run a cycle at a different level of detail.

## What TOGAF 10 consists of

The standard has two components.

| Component | What it holds | How to use it |
|---|---|---|
| **Fundamental Content** | The stable, universal concepts, in six documents | Learn this first |
| **Series Guides** | Topic-specific guidance, such as Business Capabilities, Value Streams, Agile Sprints, Microservices, and Risk and Security | Pick the ones your work needs |

The six Fundamental Content documents and where this guide covers them:

| Document | Covered in |
|---|---|
| Introduction and Core Concepts | `01`, `02` |
| Architecture Development Method | `03` |
| ADM Techniques | `06` |
| Applying the ADM | `03`, `12` |
| Architecture Content | `04`, `05`, `08`, `09` |
| Enterprise Architecture Capability and Governance | `07`, `14` |

The Open Group's catalogue notes that Technical Corrigendum 1 was applied to the standard in May 2025. Use a copy that includes it.

## Contents and status

| Folder | Source module | Level | Status |
|---|---|---|---|
| [`00-Learning-Roadmap`](00-Learning-Roadmap/README.md) | Learning methodology | All | **Written** |
| [`01-Enterprise-Architecture-Fundamentals`](01-Enterprise-Architecture-Fundamentals/README.md) | Module 1 | 1 | **Written** |
| [`02-TOGAF-Framework-Overview`](02-TOGAF-Framework-Overview/README.md) | Module 1 (TOGAF topics) | 1 | **Written** |
| [`03-Architecture-Development-Method`](03-Architecture-Development-Method/README.md) | Module 2 | 2 | **Written** |
| [`04-Architecture-Domains`](04-Architecture-Domains/README.md) | Module 4 | 3 | **Written** |
| [`05-Architecture-Content-Framework`](05-Architecture-Content-Framework/README.md) | Module 5 | 3 | **Written** |
| [`06-Architecture-Techniques`](06-Architecture-Techniques/README.md) | Module 3 | 4 | **Written** |
| [`07-Architecture-Governance`](07-Architecture-Governance/README.md) | Module 6 | 4 | **Written** |
| [`08-Architecture-Repository`](08-Architecture-Repository/README.md) | Module 7 | 4 | **Written** |
| [`09-Architecture-Views-and-Modelling`](09-Architecture-Views-and-Modelling/README.md) | Module 8 | 3 | **Written** |
| [`10-Modern-Software-Architecture`](10-Modern-Software-Architecture/README.md) | Module 9 | 5 | **Written** |
| [`11-Cloud-and-Azure-Architecture`](11-Cloud-and-Azure-Architecture/README.md) | Module 10 | 5 | **Written** |
| [`12-Agile-and-DevOps-Architecture`](12-Agile-and-DevOps-Architecture/README.md) | Module 11 | 5 | **Written** |
| [`13-Enterprise-Transformation`](13-Enterprise-Transformation/README.md) | Module 12 | 6 | **Written** |
| [`14-Architecture-Leadership`](14-Architecture-Leadership/README.md) | Module 13 | 6 | **Written** |
| [`15-Capstone-Enterprise-Modernization`](15-Capstone-Enterprise-Modernization/README.md) | Capstone | 7 | **Written** |
| [`16-Certification-Preparation`](16-Certification-Preparation/README.md) | Module 14 | 7 | **Written** |
| [`17-Templates-and-Checklists`](17-Templates-and-Checklists/README.md) | Supports all modules | All | **Written** |
| [`18-Glossary-and-References`](18-Glossary-and-References/README.md) | Supports all modules | All | **Written** |

## Conventions

### Official or interpretation?

Every note labels its claims, because interview and exam answers depend on the difference.

| Label | Meaning |
|---|---|
| **[TOGAF]** | A concept from the TOGAF Standard, paraphrased |
| **[Series Guide]** | From a TOGAF Series Guide |
| **[Practice]** | Common industry practice or this guide's recommendation. Not a TOGAF requirement |
| **[Verify]** | Not confirmed against an official source. Check before relying on it |

TOGAF is a framework to be tailored, so even **[TOGAF]** items are rarely mandatory for every project.

### Terms that are easy to get wrong

| You may hear | What to know |
|---|---|
| "Architecture Review Board (ARB)" | **[TOGAF]** uses *Architecture Board*. ARB is a common company name for a similar body |
| "Architecture Decision Record (ADR)" | **[Practice]** Useful with TOGAF, but it comes from the software community |
| "Architecture runway" | **[Practice]** A SAFe term |
| "Phase C: Information Systems Architecture" | **[TOGAF]** The phase name is plural, *Architectures*, because it covers Data and Application |
| "Standards Information Base", "Governance Log" | TOGAF 9.x names. **[Verify]** the 10th Edition names, believed to be *Standards Library* and *Governance Repository* |
| "TOGAF 10 Certified" | No such certification. The current ones are *TOGAF Enterprise Architecture Foundation* and *Practitioner* |
| "TOGAF diagrams use ArchiMate" | They are separate standards. TOGAF does not require any one modelling language |

### Running example

Notes share one fictional insurer, **Meridian Insurance**. It runs a Java 8 monolith on Oracle and is moving to Spring Boot services on Azure. The capstone completes that transformation, so work done in earlier modules carries forward.

### Note format

Each topic note uses the same 17 sections: overview, why it matters, key concepts, terminology, detailed explanation, diagrams, enterprise example, Java/Spring Boot view, Azure view, decisions and trade-offs, common mistakes, best practices, interview questions, certification questions, exercise, summary, and references.

## References

- [TOGAF Standard, 10th Edition (C220)](https://publications.opengroup.org/c220)
- [TOGAF Series Guides catalogue](https://publications.opengroup.org/guides/togaf)
- [TOGAF overview](https://www.opengroup.org/togaf)
- [TOGAF certification portfolio](https://www.opengroup.org/certifications/togaf-certification-portfolio)
- [Online TOGAF Standard](https://pubs.opengroup.org/togaf-standard/) (requires an Open Group login)

TOGAF and ArchiMate are registered trademarks of The Open Group. This is an independent study guide, not an official publication, and it paraphrases rather than reproduces the standard.
