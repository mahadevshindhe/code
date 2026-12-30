# 06. Architecture Development Techniques

[Back to the guide](../README.md) | [Roadmap, Level 4](../00-Learning-Roadmap/README.md)

Techniques are the tools you use inside the ADM phases. You do not need all of them on every project. Choose the one that answers your current question.

1. [Understanding the need](01-understanding-the-need.md): principles, stakeholders, viewpoints and business scenarios.
2. [Analysing the change](02-analysing-the-change.md): capability assessment, gap analysis, patterns and interoperability.
3. [Readiness and risk](03-readiness-and-risk.md): transformation readiness and risk management.
4. [Deciding and planning](04-deciding-and-planning.md): trade-off analysis, partitioning and migration planning.

## Which technique answers which question?

| Question | Technique | Main phases |
|---|---|---|
| What rules guide us? | Architecture principles | Preliminary, A |
| Who matters, and what do they care about? | Stakeholder management | A, then all |
| How do we show it to them? | Views and viewpoints | A to D |
| What does the business really need? | Business (architecture) scenarios | A, B |
| How good are we at this today? | Business capability assessment | A, B |
| What is missing, extra or changed? | Gap analysis | B, C, D |
| Has this problem been solved before? | Architecture patterns | B to E |
| What must work together, and how closely? | Interoperability requirements | A to E |
| Can the organization absorb this change? | Transformation readiness | A, E, F |
| What could go wrong? | Risk management | All |
| Which option is best? | Trade-off analysis | B to E |
| How do we divide the architecture work? | Architecture partitioning | Preliminary, A |
| In what order do we change? | Migration planning | E, F |

## The techniques in a modernization

```mermaid
flowchart LR
    U["UNDERSTAND<br/>stakeholders,<br/>scenarios,<br/>principles"] --> A["ANALYSE<br/>capabilities,<br/>gaps, patterns,<br/>interoperability"]
    A --> C["CHECK<br/>readiness,<br/>risk"]
    C --> D["DECIDE<br/>trade-offs"]
    D --> P["PLAN<br/>partitions,<br/>migration"]
    C -.->|"not ready"| U
    P -.->|"new risk"| C
```

## A quick warning

A completed technique is not a decision. A risk table, a score or a readiness chart supports a conversation between people who must live with the result.
