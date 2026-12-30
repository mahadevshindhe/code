# Revision Notes

[Module index](README.md) | Next: [Practice test 1](02-practice-test-foundation.md)

These notes paraphrase TOGAF concepts **[TOGAF]** from general knowledge. Exact wording matters in the exam, so compare definitions with the official standard.

## The ADM phases

| Phase | Purpose in one line | Remember |
|---|---|---|
| **Preliminary** | Prepare the organization to do architecture | Principles, tailoring, governance, footprint |
| **A. Architecture Vision** | Agree scope, vision and approval to proceed | Statement of Architecture Work, stakeholders |
| **B. Business Architecture** | Describe how the business must work | Capabilities, value streams, organization |
| **C. Information Systems Architectures** | Data and Application | Either one can come first |
| **D. Technology Architecture** | Platforms and infrastructure that support C | Technology services and components |
| **E. Opportunities and Solutions** | Turn gaps into work packages and transitions | *First complete* roadmap. Build, buy or reuse |
| **F. Migration Planning** | *Finalize* roadmap and plan | Cost, benefit, priority |
| **G. Implementation Governance** | Make sure that implementation conforms | Architecture Contracts, compliance |
| **H. Architecture Change Management** | Keep the architecture relevant | Monitor, assess, decide on a new cycle |
| **Requirements Management** | Handle requirements through *all* phases | In the centre. It manages, and does not decide priority alone |

### E or F?

E *identifies* and groups. F *confirms*, prioritizes and plans in detail. "First complete version" points to E, and "finalize" points to F.

### G or H?

G looks at *projects now*. H looks at *the architecture over time*.

## Main documents

| Document | Answers | Mainly |
|---|---|---|
| Request for Architecture Work | Please start. From the sponsor | Before A |
| Statement of Architecture Work | What will be done, by when and how | A |
| Architecture Vision | High-level picture of the result | A |
| Communications Plan | Who receives what, and when | A |
| Architecture Definition Document | *Qualitative*: the architecture itself | B, C, D, updated later |
| Architecture Requirements Specification | *Quantitative*: what must be met | B, C, D, updated later |
| Architecture Roadmap | Work packages on a timeline | B to F |
| Implementation and Migration Plan | How and when to deliver | E outline, F final |
| Architecture Contract | Agreement on delivery and conformance | G |
| Compliance Assessment | Result of a check | G |
| Change Request | Proposal to change the architecture | H |

## Content terms

| Term | Key words |
|---|---|
| **Deliverable** | Contractually specified, formally reviewed and agreed |
| **Artifact** | One aspect. A catalog, matrix or diagram |
| **Building block** | A potentially reusable component |
| **ABB** | What is needed. Guides the SBB |
| **SBB** | What provides it. Product or vendor related |
| **Metamodel** | Defines the types of thing, and their relationships |

**Catalog** = a list. **Matrix** = relationships between two lists. **Diagram** = a picture.

## Stakeholders

*Stakeholder* has a **concern**. A **viewpoint** defines how to answer it. A **view** is what the stakeholder sees. The viewpoint is the recipe, and the view is the meal.

| | Low interest | High interest |
|---|---|---|
| **High power** | Keep satisfied | Key players |
| **Low power** | Minimal effort | Keep informed |

## Techniques

| Technique | Key fact |
|---|---|
| Principles | Name, Statement, Rationale, Implications |
| Business scenarios | Discover and explain business needs |
| Gap analysis | Baseline against target. Finds things *left out by mistake* too |
| Interoperability | Defined and refined through the phases |
| Readiness assessment | Is the organization ready to change? |
| Risk | *Initial* before action, *residual* after |
| Capability-based planning | Plan around business results |

## Repository and Continuum

| Repository part | Holds |
|---|---|
| Metamodel | Structure |
| Architecture Capability | How the practice works |
| Architecture Landscape | Architectures now and planned: strategic, segment, capability |
| Standards Library | What must be followed |
| Reference Library | What may be reused |
| Governance Repository | Records of governance |
| Requirements Repository | Agreed requirements |
| Solutions Landscape | SBBs in use or planned |

**[Verify]** names for the 10th Edition. Version 9 used *Standards Information Base* and *Governance Log*.

**Continuum**, generic to specific: *Foundation, Common Systems, Industry, Organization-Specific*. One for architecture and one for solutions.

## Compliance levels

| Level | Specification compared with implementation |
|---|---|
| **Irrelevant** | Nothing in common |
| **Consistent** | Some in common, and those match. Others exist on both sides |
| **Compliant** | Some specified features are missing. Everything implemented is specified and matches |
| **Conformant** | All specified features are there, and there are extra ones |
| **Fully conformant** | The two match completely |
| **Non-conformant** | Something was implemented against the specification |

*Compliant* = less than the specification, but nothing outside it. *Conformant* = all of it, and more.

## Scope and iteration

**Four dimensions of scope:** breadth, depth, time period, architecture domains.

| Iteration cycle | Phases |
|---|---|
| Architecture Capability | Preliminary, A |
| Architecture Development | B, C, D |
| Transition Planning | E, F |
| Architecture Governance | G, H |

## Kinds of change in Phase H

| Kind | Handled by |
|---|---|
| **Simplification** | Normal change management |
| **Incremental** | Change management, perhaps part of the architecture again |
| **Re-architecting** | A new ADM cycle |

## Pairs that are easily confused

| | |
|---|---|
| Vision and Business Architecture | High-level picture against detailed description |
| Request and Statement of Architecture Work | Asks against agrees |
| Transition Architecture and work package | A *state* against *work* |
| Repository and Continuum | Store against classification |
| Constraint and assumption | Limits us against believed to be true |
| Principle and standard | General guide against specific rule |

## Check yourself

Cover the right-hand columns, and explain each row aloud. If you hesitate for more than five seconds, mark it, and repeat tomorrow.
