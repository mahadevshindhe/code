# 03. The Architecture Development Method (ADM)

[Back to the guide](../README.md) | [Roadmap, Level 2](../00-Learning-Roadmap/README.md)

The ADM is TOGAF's method for developing and governing architecture. This page explains how it works as a whole. Each phase then has its own note.

| Phase | Note | Status |
|---|---|---|
| Preliminary | [Prepare the organization](Preliminary-Phase/README.md) | **Written** |
| A | [Architecture Vision](Phase-A-Architecture-Vision/README.md) | **Written** |
| B | [Business Architecture](Phase-B-Business-Architecture/README.md) | **Written** |
| C | [Information Systems Architectures (Data and Application)](Phase-C-Information-Systems/README.md) | **Written** |
| D | [Technology Architecture](Phase-D-Technology-Architecture/README.md) | **Written** |
| E | [Opportunities and Solutions](Phase-E-Opportunities-Solutions/README.md) | **Written** |
| F | [Migration Planning](Phase-F-Migration-Planning/README.md) | **Written** |
| G | [Implementation Governance](Phase-G-Implementation-Governance/README.md) | **Written** |
| H | [Architecture Change Management](Phase-H-Change-Management/README.md) | **Written** |
| All | [Requirements Management](Requirements-Management/README.md) | **Written** |

## The shape of the ADM

The phases form four groups. TOGAF describes an iteration cycle for each **[TOGAF]**.

```mermaid
flowchart LR
    subgraph CAP["Architecture Capability"]
        P["Preliminary"] --> A["A: Vision"]
    end
    subgraph DEV["Architecture Development"]
        B["B: Business"] --> C["C: Information<br/>Systems"] --> D["D: Technology"]
    end
    subgraph TRN["Transition Planning"]
        E["E: Opportunities<br/>and Solutions"] --> F["F: Migration<br/>Planning"]
    end
    subgraph GOV["Architecture Governance"]
        G["G: Implementation<br/>Governance"] --> H["H: Change<br/>Management"]
    end
    A --> B
    D --> E
    F --> G
    H -.->|"new cycle"| A
```

| Group | You are deciding | Main result |
|---|---|---|
| Capability | Whether, why and how to do this work | Approved Statement of Architecture Work |
| Development | What must change | Baseline, target and gaps |
| Transition | How to get there safely | Roadmap and Implementation and Migration Plan |
| Governance | Whether delivery matches intent | Compliant solutions and managed change |

## Requirements Management sits at the centre

Requirements Management is a continuous process, not a step between two phases. It stores requirements, tracks changes and passes them to the phase that must act. It does not itself decide priorities or resolve the requirement: the relevant phase does that. **[TOGAF]**

| Phase | Gives to Requirements Management | Receives from it |
|---|---|---|
| Preliminary | How requirements will be handled | Lessons from earlier cycles |
| A | High-level requirements and constraints | Existing requirements that affect scope |
| B, C, D | Detailed and newly found requirements | Changes that affect the target |
| E, F | Requirements allocated to work packages | Changes that affect order or priority |
| G | Requirements that delivery shows to be unrealistic | The agreed set to check compliance against |
| H | New requirements from change requests | History, to judge the size of a change |

**Example.** During Phase D, Meridian learns that a regulator now requires claims records to be kept for ten years, not seven. The change is recorded, then assessed: Data Architecture (Phase C) must change retention, Technology (Phase D) must change storage, and the vision (Phase A) is unaffected. Only the affected work is reopened.

## Iteration

The ADM can iterate in three ways **[TOGAF]**:

1. **Around the whole cycle:** each cycle adds to the architecture.
2. **Between phases:** return to an earlier phase when you learn something new.
3. **Within a phase:** refine until the result is good enough to support the decision.

You can also start development from either end:

| Approach | Use when |
|---|---|
| **Baseline first** | The current state is poorly understood and constrains the change |
| **Target first** | The target is clear or the current state will mostly be replaced |

For Meridian, baseline first suits PolicyCore, whose hidden coupling is the main risk.

## Setting the scope

Agree four dimensions before starting **[TOGAF]**:

| Dimension | Question | Meridian |
|---|---|---|
| Breadth | Which parts of the enterprise? | Policy, claims and customer, including Northway |
| Depth | How much detail? | Enough to choose and order the work |
| Time period | How far ahead? | Three years, with yearly transition states |
| Domains | Which of the four? | All four, with technology lighter at first |

## Tailoring by size

These are suggestions, not TOGAF rules **[Practice]**.

| Situation | Sensible use of the ADM |
|---|---|
| Small change within existing standards | No cycle. Follow the standards and write an ADR |
| One new solution | Short Phase A, focused B to D, light E to G |
| Multi-year modernization | Full cycle, repeated for each transition |
| Company merger | Strong Preliminary, A and B, because operating models must be settled first |

## How each phase note is organized

Each note uses the guide's 17 sections. Section 5 contains the phase's objectives, activities, inputs, outputs, stakeholders, artifacts and key questions. Objectives, steps and outputs are paraphrased from the standard, so check official wording before an exam.

## References

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method* and *Applying the ADM*
- [A Practitioners' Approach to Developing Enterprise Architecture Following the TOGAF ADM (G186)](https://publications.opengroup.org/guides/togaf/g186)
- [Applying the TOGAF ADM using Agile Sprints (G210)](https://publications.opengroup.org/guides/togaf/g210)
