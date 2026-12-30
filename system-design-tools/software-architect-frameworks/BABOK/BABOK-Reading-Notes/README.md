# BABOK Reading Notes for a Java Solution Architect

Short notes on the **BABOK® Guide v3** (Business Analysis Body of Knowledge, published by IIBA). Each note takes 10 to 20 minutes to read.

BABOK helps you find the right problem and prove that the solution worked. [TOGAF](../../TOGAF/TOGAF-Learning-Guide/README.md) helps you design and govern the architecture in between.

## The whole guide in one picture

```mermaid
flowchart TB
    SA["Strategy Analysis<br/>Why change?"] --> RA["Requirements Analysis and<br/>Design Definition<br/>What do we need, and which option?"]
    RA --> SE["Solution Evaluation<br/>Did it deliver value?"]
    SE -->|"new needs"| SA
    PM["Planning and Monitoring<br/>How will we do the analysis?"] -.-> SA
    PM -.-> RA
    PM -.-> SE
    EC["Elicitation and Collaboration<br/>What do people know and want?"] <--> SA
    EC <--> RA
    EC <--> SE
    LC["Requirements Life Cycle Management<br/>Is everything traced, current and agreed?"] <--> RA
```

These six **knowledge areas** contain 30 tasks. They are not project phases. You can do them in any order, repeat them, or run several at once.

## Reading order

| # | Note | Question it answers |
|---|---|---|
| 1 | [Fundamentals](01-fundamentals.md) | What is business analysis, and what are its main ideas? |
| 2 | [Planning and Monitoring](02-planning-and-monitoring.md) | How will we do the analysis? |
| 3 | [Elicitation and Collaboration](03-elicitation-and-collaboration.md) | How do we learn what people need? |
| 4 | [Requirements Life Cycle](04-requirements-life-cycle.md) | How do we control requirements? |
| 5 | [Strategy Analysis](05-strategy-analysis.md) | Why change, and to what? |
| 6 | [Requirements Analysis and Design Definition](06-requirements-analysis-and-design.md) | What exactly do we need, and which option is best? |
| 7 | [Solution Evaluation](07-solution-evaluation.md) | Did it work? |
| 8 | [Competencies and Perspectives](08-competencies-and-perspectives.md) | What skills are needed, and how does context change the work? |
| 9 | [Techniques](09-techniques.md) | Which of the 50 techniques should I use? |
| 10 | [BABOK for Architects](10-babok-for-architects.md) | How does this fit TOGAF, Java, Azure, Agile and AI? |
| 11 | [Worked Case Study](11-case-study.md) | What does it look like from start to finish? |
| 12 | [Certification and Practice Questions](12-certification.md) | How do I prepare for the exam? |
| 13 | [Templates and Glossary](13-templates-and-glossary.md) | What can I copy, and what does this word mean? |

**Short of time?** Read 1, 5, 6 and 11.

**Studying for an exam?** Read 1 to 9 in order, then 12.

## Four-week plan

| Week | Read | Do |
|---|---|---|
| 1 | 1, 2, 3 | Interview one person about a real problem. Send them your notes to confirm |
| 2 | 4, 5 | Write a one-page current state, future state and gap for a system you know |
| 3 | 6, 7 | Write five testable requirements. Compare three options, including "do nothing" |
| 4 | 8 to 13 | Repeat the case study for your own project, then try the practice questions |

## Labels

| Label | Meaning |
|---|---|
| **[BABOK]** | From the BABOK Guide v3, in simpler words |
| **[Practice]** | Common practice or advice from these notes. BABOK does not require it |
| **[Verify]** | Not confirmed with an official source. Check before you rely on it |

The task notes (2 to 7) follow BABOK unless marked otherwise. All examples, code and architect advice are **[Practice]**.

## Running example

The notes use **Meridian Insurance**, the same fictional company as the TOGAF guide. It has a Java 8 monolith (PolicyCore), a claims application (ClaimsDesk) and one shared Oracle database. See the [Meridian landscape](../../TOGAF/TOGAF-Learning-Guide/01-Enterprise-Architecture-Fundamentals/00-meridian-landscape.md). All its figures are invented.

## Official sources

- [BABOK Guide on the IIBA KnowledgeHub](https://www.iiba.org/knowledgehub/business-analysis-body-of-knowledge-babok-guide/) (some pages may need IIBA membership)
- [The Business Analysis Standard](https://www.iiba.org/knowledgehub/the-business-analysis-standard/preface/), a shorter companion document
- [CBAP exam blueprint](https://www.iiba.org/business-analysis-certifications/cbap/cbap-competencies/)

BABOK, CBAP, CCBA and ECBA are IIBA trademarks. These notes are independent, and paraphrase the guide rather than reproduce it.
