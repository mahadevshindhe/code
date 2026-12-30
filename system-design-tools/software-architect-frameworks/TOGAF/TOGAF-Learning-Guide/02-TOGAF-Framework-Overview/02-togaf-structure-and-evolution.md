# TOGAF Structure and Evolution

Previous: [Frameworks compared](01-ea-frameworks-compared.md) | [Module index](README.md) | Next: [The ADM](../03-Architecture-Development-Method/README.md)

## 1. Topic overview

This note explains how the TOGAF Standard, 10th Edition is organized, how TOGAF developed, and what changed from version 9.2.

## 2. Why it matters

Many books, courses, job descriptions and colleagues still use 9.x terms. You need to translate between versions, find the right document quickly, and avoid studying outdated material for the exam.

## 3. Key concepts

- **Stable core, changing guidance.** The 10th Edition separates concepts that rarely change from advice that does.
- **Modular.** Parts can be updated without reissuing everything.
- **Evolution, not replacement.** The ADM and its phases remain recognizable from version 9.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| TOGAF Fundamental Content | The essential, lasting concepts | [TOGAF] |
| TOGAF Series Guides | Guidance on applying TOGAF to specific topics. Part of the standard | [TOGAF] |
| TOGAF Library | A wider collection of supporting resources | [TOGAF] |
| Technical Corrigendum | An official set of corrections to a published standard | [TOGAF] |

## 5. Detailed explanation

### Fundamental Content

| Document | Go here for |
|---|---|
| **Introduction and Core Concepts** | Definitions and the overall picture |
| **Architecture Development Method** | Each phase's objectives, inputs, steps and outputs |
| **ADM Techniques** | Principles, stakeholders, gap analysis, risk, migration planning |
| **Applying the ADM** | Iteration, architecture levels and partitioning |
| **Architecture Content** | Deliverables, artifacts, building blocks, Enterprise Continuum, repository |
| **Enterprise Architecture Capability and Governance** | Architecture Board, compliance, contracts, skills |

### Series Guides worth knowing first

| Your need | Guide |
|---|---|
| How practitioners really use the ADM | A Practitioners' Approach to Developing Enterprise Architecture (G186) |
| Business Architecture | Business Capabilities (G211), Value Streams (G178) |
| Agile delivery | Applying the ADM using Agile Sprints (G210), Enabling Enterprise Agility (G20F) |
| Microservices | Microservices Architecture (G21I) |
| Security | Integrating Risk and Security (G152) |

### A short history

| Year | Release | Significance |
|---|---|---|
| 1995 | Version 1 | Based on TAFIM, a US Department of Defense framework |
| 2002 | Version 8 | Widened from technology to Enterprise Architecture |
| 2009 | Version 9 | Major restructure, with a more formal content framework |
| 2011 | Version 9.1 | Corrections and clarifications |
| 2018 | Version 9.2 | Stronger Business Architecture, updated metamodel, older reference models moved out of the core |
| 2022 | 10th Edition | Split into Fundamental Content and Series Guides |
| 2025 | Technical Corrigendum 1 | Corrections applied to the 10th Edition |

The 9.2 and 2025 rows were checked against The Open Group's pages. The other dates come from general knowledge **[Verify]**.

### 9.2 compared with the 10th Edition

| Topic | 9.2 | 10th Edition |
|---|---|---|
| **Form** | One document in six parts | Six Fundamental Content documents plus Series Guides |
| **ADM phases** | Preliminary, A to H, Requirements Management | The same phases |
| **How-to guidance** | Limited in the core, with separate guides | Greatly expanded, and the guides are part of the standard |
| **Topics such as Agile and digital** | Mostly outside the core | Covered by Series Guides |
| **Certification names** | TOGAF 9 Foundation, TOGAF 9 Certified | TOGAF Enterprise Architecture Foundation, Practitioner |

### Finding 9.2 content in the 10th Edition

| 9.2 part | Now mainly in |
|---|---|
| I: Introduction | Introduction and Core Concepts |
| II: ADM | Architecture Development Method |
| III: ADM Guidelines and Techniques | ADM Techniques, and Applying the ADM |
| IV: Architecture Content Framework | Architecture Content |
| V: Enterprise Continuum and Tools | Architecture Content |
| VI: Architecture Capability Framework | Enterprise Architecture Capability and Governance |

This mapping is a study aid, not an official conversion table **[Verify]**.

## 6. Architecture diagrams

```mermaid
flowchart TB
    T["TOGAF Standard, 10th Edition"] --> F["Fundamental Content<br/>stable concepts"]
    T --> S["Series Guides<br/>topic guidance"]
    F --> F1["Introduction and Core Concepts"]
    F --> F2["Architecture Development Method"]
    F --> F3["ADM Techniques"]
    F --> F4["Applying the ADM"]
    F --> F5["Architecture Content"]
    F --> F6["EA Capability and Governance"]
    S --> S1["Business Architecture"]
    S --> S2["Agile and digital"]
    S --> S3["Security, data, microservices"]
```

The Series Guide groups shown are for this diagram only, not official categories.

## 7. Real-world enterprise example

Meridian had an architecture handbook based on 9.1, and management asked whether it needed rewriting for the 10th Edition.

The team compared the two and found that its phases, principles and governance still held. It made only three changes:

1. Updated references and certification names.
2. Added guidance on Agile iterations from the Series Guides, since teams had been working around the handbook here.
3. Removed templates nobody had used in a year.

A version change is a good reason to review your tailoring. It is rarely a reason to start again.

## 8. Java/Spring Boot implementation perspective

The modular structure resembles a stable API with separately released modules: the core changes slowly, and extensions change as needed.

The same idea suits your own standards. Keep a short, stable core ("services expose versioned APIs") separate from guidance that changes often ("our current Spring Boot baseline"). A framework upgrade then changes a guide, not a principle.

## 9. Azure/cloud implementation perspective

Fundamental Content does not tell you which cloud service to choose, and this is deliberate. For Azure work, use each source for its own purpose:

| Question | Source |
|---|---|
| Which capability are we improving, and why? | Your architecture, developed with the ADM |
| How do we organize subscriptions and policy? | Cloud Adoption Framework |
| Is this workload well designed? | Well-Architected Framework |
| What are this service's limits? | Azure product documentation |

## 10. Architecture decisions and trade-offs

| Decision | Consider |
|---|---|
| Update a 9.x practice now or gradually | Gradual is usually enough, because the ADM remains familiar |
| Read everything or read by need | Read Fundamental Content for certification, and guides as work requires |
| Study older books | Good for concepts. Check terms and exam details against current sources |

## 11. Common mistakes

- Believing Series Guides are unofficial. They are part of the standard.
- Treating every Series Guide as mandatory.
- Saying "TOGAF 10 Certified". No certification has that name.
- Studying from 9.x practice exams without checking differences.
- Relying on the old Technical Reference Model or III-RM. The Open Group's catalogue marks those guides as historical.

## 12. Best practices

- Read *Introduction and Core Concepts* first, then the *ADM*.
- Keep a personal glossary of old and new terms.
- Quote the edition when you quote TOGAF.
- Get the standard from The Open Group so that you have the corrected version.

## 13. Interview questions

1. **What changed in the 10th Edition?**
   Mainly the structure: stable Fundamental Content is separated from Series Guides, with much more practical guidance. The ADM phases remain. The benefit is that guidance can change without disturbing the core.
2. **We use 9.2. Should we move?**
   There is no urgency to rebuild. Adopt the guides that solve a current problem, update terms and train new staff on the current edition.
3. **Which parts of TOGAF do you use most?**
   Choose two or three and explain their results. Naming everything suggests that you have applied little of it.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. The two components of the TOGAF Standard, 10th Edition are:
   A) The ADM and ArchiMate
   B) Fundamental Content and Series Guides
   C) Foundation and Practitioner
   D) Architecture Continuum and Solutions Continuum
   **Answer: B.** C names certification levels, and D names parts of the Enterprise Continuum.
2. Where would you look first for the objectives and steps of Phase C?
   A) Architecture Content
   B) Architecture Development Method
   C) Applying the ADM
   D) Enterprise Architecture Capability and Governance
   **Answer: B.**

## 15. Practical exercise

1. Draw the structure of the 10th Edition from memory.
2. For each situation, name the document you would open:
   - an architecture contract is needed
   - a gap analysis is due
   - you must define an artifact
   - you need to divide architecture work between teams
3. Choose two Series Guides for your current work and explain why.

**Answers to step 2:** EA Capability and Governance; ADM Techniques; Architecture Content; Applying the ADM.

## 16. Summary and key takeaways

- The 10th Edition has six Fundamental Content documents and a growing set of Series Guides.
- Its main change is structure and guidance, not the ADM phases.
- Series Guides are official, but you choose those you need.
- Know the 9.x terms, because you will still meet them.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition (C220)](https://publications.opengroup.org/c220)
- [TOGAF Series Guides catalogue](https://publications.opengroup.org/guides/togaf)
- [A Practitioners' Approach to Developing Enterprise Architecture Following the TOGAF ADM (G186)](https://publications.opengroup.org/guides/togaf/g186)
- [TOGAF certification portfolio](https://www.opengroup.org/certifications/togaf-certification-portfolio)
