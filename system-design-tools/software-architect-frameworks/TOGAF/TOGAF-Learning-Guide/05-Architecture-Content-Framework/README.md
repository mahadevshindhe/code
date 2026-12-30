# 05. Architecture Content Framework

[Back to the guide](../README.md) | [Roadmap, Level 3](../00-Learning-Roadmap/README.md)

The ADM says how to work. The content framework describes what that work produces, and how the pieces relate.

1. [Deliverables, artifacts and building blocks](01-deliverables-artifacts-building-blocks.md): the three terms that people confuse most.
2. [Content framework and metamodel](02-content-framework-and-metamodel.md): catalogs, matrices, diagrams, and the model behind them.
3. [Key deliverables](03-key-deliverables.md): the Architecture Definition Document, requirements specification, roadmap and contract.
4. [Worked document set](04-worked-document-set.md): completed examples for one Meridian work package.

Blank versions for your own work will be in `17-Templates-and-Checklists`.

## The short version

```mermaid
flowchart LR
    BB["Building blocks<br/>parts of the enterprise"] -->|"are described by"| AR["Artifacts<br/>catalogs, matrices, diagrams"]
    AR -->|"are collected in"| DE["Deliverables<br/>agreed documents"]
    DE -->|"are stored in"| RE["Architecture Repository"]
    AR -->|"are stored in"| RE
```
