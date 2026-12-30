# Glossary

[Index](README.md)

Definitions are paraphrased. For the exam, use the official wording. Origin: **T** = TOGAF, **S** = Series Guide, **I** = industry or practice, **A** = ArchiMate, **Z** = Azure.

## A to C

| Term | Meaning | Origin | More |
|---|---|---|---|
| **ADM**, Architecture Development Method | TOGAF's method for developing and managing architecture | T | [Module 2](../03-Architecture-Development-Method/README.md) |
| **ADR**, Architecture Decision Record | Short record of a decision, its reason and consequences | I | [Decisions](../07-Architecture-Governance/03-decisions-exceptions-technical-debt.md) |
| **Agent**, AI | System in which a model chooses steps and uses tools | I | [Data and AI](../10-Modern-Software-Architecture/04-data-and-ai.md) |
| **Anti-corruption layer** | Translation that protects a new model from an old one | I | [Structure](../10-Modern-Software-Architecture/01-structuring-applications.md) |
| **ArchiMate** | Modelling language of The Open Group, separate from TOGAF | A | [ArchiMate](../09-Architecture-Views-and-Modelling/04-archimate-and-togaf.md) |
| **Architecture Board** | Body that oversees architecture governance | T | [Governance](../07-Architecture-Governance/01-governance-and-architecture-board.md) |
| **ABB**, Architecture Building Block | Describes what is needed, and guides an SBB | T | [Building blocks](../05-Architecture-Content-Framework/01-deliverables-artifacts-building-blocks.md) |
| **Architecture Contract** | Agreement on delivery, quality and conformance | T | [Contracts](../07-Architecture-Governance/02-standards-compliance-contracts.md) |
| **Architecture Definition Document** | Container for the main architecture content | T | [Capstone 12](../15-Capstone-Enterprise-Modernization/12-architecture-definition-document.md) |
| **Architecture domain** | Area of architecture: Business, Data, Application, Technology | T | [Module 4](../04-Architecture-Domains/README.md) |
| **Architecture Landscape** | Architectures of the enterprise, now and planned | T | [Repository](../08-Architecture-Repository/01-architecture-repository.md) |
| **Architecture Requirements Specification** | Measurable requirements for the implementation | T | [Deliverables](../05-Architecture-Content-Framework/03-key-deliverables.md) |
| **Architecture Roadmap** | Work packages on a timeline | T | [Capstone 9](../15-Capstone-Enterprise-Modernization/09-roadmap.md) |
| **Architecture runway** | Foundation that is ready for coming features | I, SAFe | [Agile](../12-Agile-and-DevOps-Architecture/01-agile-enterprise-architecture.md) |
| **Architecture Vision** | High-level picture of the result, from Phase A | T | [Phase A](../03-Architecture-Development-Method/Phase-A-Architecture-Vision/README.md) |
| **Artifact** | Work product for one aspect: catalog, matrix or diagram | T | [Content](../05-Architecture-Content-Framework/01-deliverables-artifacts-building-blocks.md) |
| **Baseline** | The present state that is the starting point | T | [Gap analysis](../06-Architecture-Techniques/02-analysing-the-change.md) |
| **Bounded context** | Area in which a term has one precise meaning | I, DDD | [Structure](../10-Modern-Software-Architecture/01-structuring-applications.md) |
| **Business capability** | A particular ability of a business, independent of how it is done | T, S | [Phase B](../03-Architecture-Development-Method/Phase-B-Business-Architecture/README.md) |
| **Business scenario** | Technique for discovering and explaining needs | T, S | [Understanding the need](../06-Architecture-Techniques/01-understanding-the-need.md) |
| **C4** | Four levels of software diagram, by Simon Brown | I | [C4 and UML](../09-Architecture-Views-and-Modelling/03-c4-and-uml.md) |
| **Compliance assessment** | Result of checking an implementation | T | [Compliance](../07-Architecture-Governance/02-standards-compliance-contracts.md) |
| **Concern** | Something important to a stakeholder | T | [Views](../09-Architecture-Views-and-Modelling/01-stakeholders-viewpoints-views.md) |

## D to I

| Term | Meaning | Origin | More |
|---|---|---|---|
| **Data mesh** | Domains own analytical data as products | I | [Data and AI](../10-Modern-Software-Architecture/04-data-and-ai.md) |
| **Deliverable** | Work product that is formally agreed | T | [Content](../05-Architecture-Content-Framework/01-deliverables-artifacts-building-blocks.md) |
| **Dispensation** | Approved departure, for a time and with conditions | T | [Exceptions](../07-Architecture-Governance/03-decisions-exceptions-technical-debt.md) |
| **Distributed monolith** | Services that must change or run together | I | [Structure](../10-Modern-Software-Architecture/01-structuring-applications.md) |
| **Enterprise** | Any group of organizations with common goals | T | [Module 1](../01-Enterprise-Architecture-Fundamentals/01-what-is-enterprise-architecture.md) |
| **Enterprise Continuum** | Classification from generic to specific | T | [Continuum](../08-Architecture-Repository/02-enterprise-continuum.md) |
| **Event** | Record that something has happened | I | [Connecting](../10-Modern-Software-Architecture/02-connecting-systems.md) |
| **Fitness function** | Objective check of an architecture characteristic | I | [Continuous](../12-Agile-and-DevOps-Architecture/02-continuous-architecture-and-devops.md) |
| **Foundation Architecture** | The most generic level of the Architecture Continuum | T | [Continuum](../08-Architecture-Repository/02-enterprise-continuum.md) |
| **Gap** | Difference between baseline and target | T | [Gap analysis](../06-Architecture-Techniques/02-analysing-the-change.md) |
| **Governance Repository** | Records of governance. *Governance Log* in 9.x **[Verify]** | T | [Repository](../08-Architecture-Repository/01-architecture-repository.md) |
| **Hexagonal architecture** | Business core with ports and adapters | I | [Structure](../10-Modern-Software-Architecture/01-structuring-applications.md) |
| **Idempotent** | Repeating has the same effect as doing it once | I | [Connecting](../10-Modern-Software-Architecture/02-connecting-systems.md) |
| **Interoperability** | Ability to share information and services | T | [Analysing](../06-Architecture-Techniques/02-analysing-the-change.md) |

## L to R

| Term | Meaning | Origin | More |
|---|---|---|---|
| **Landing zone** | Prepared cloud environment with governance | Z, I | [Landing zones](../11-Cloud-and-Azure-Architecture/01-adoption-and-landing-zones.md) |
| **Metamodel** | Defines types of element and their relationships | T | [Metamodel](../05-Architecture-Content-Framework/02-content-framework-and-metamodel.md) |
| **Modular monolith** | One deployable unit with enforced modules | I | [Structure](../10-Modern-Software-Architecture/01-structuring-applications.md) |
| **Outbox** | Table that stores events in the same transaction as the data | I | [Phase C](../03-Architecture-Development-Method/Phase-C-Information-Systems/README.md) |
| **Principle** | General and lasting rule that guides decisions | T | [Principles](../01-Enterprise-Architecture-Fundamentals/03-principles-and-vision.md) |
| **RAG** | Gives a model relevant content before it answers | I | [Data and AI](../10-Modern-Software-Architecture/04-data-and-ai.md) |
| **Reference Library** | Material that may be reused | T | [Repository](../08-Architecture-Repository/01-architecture-repository.md) |
| **Request for Architecture Work** | The sponsor's request that starts a cycle | T | [Deliverables](../05-Architecture-Content-Framework/03-key-deliverables.md) |
| **Requirements Management** | Handling of requirements through all phases | T | [Requirements](../03-Architecture-Development-Method/Requirements-Management/README.md) |
| **Residual risk** | Risk that remains after action | T | [Risk](../06-Architecture-Techniques/03-readiness-and-risk.md) |
| **RPO** | How much recent data may be lost | I | [Resilience](../11-Cloud-and-Azure-Architecture/03-resilience-security-hybrid.md) |
| **RTO** | How long recovery may take | I | [Resilience](../11-Cloud-and-Azure-Architecture/03-resilience-security-hybrid.md) |

## S to Z

| Term | Meaning | Origin | More |
|---|---|---|---|
| **SBB**, Solution Building Block | What provides the need, often a product | T | [Building blocks](../05-Architecture-Content-Framework/01-deliverables-artifacts-building-blocks.md) |
| **Segment Architecture** | Architecture of one business area or programme | T | [Scopes](../01-Enterprise-Architecture-Fundamentals/02-architecture-scopes-and-roles.md) |
| **Stakeholder** | Person or group with an interest in the architecture | T | [Views](../09-Architecture-Views-and-Modelling/01-stakeholders-viewpoints-views.md) |
| **Standards Library** | Standards to be followed. *Standards Information Base* in 9.x **[Verify]** | T | [Repository](../08-Architecture-Repository/01-architecture-repository.md) |
| **Statement of Architecture Work** | Agreement on scope and approach | T | [Phase A](../03-Architecture-Development-Method/Phase-A-Architecture-Vision/README.md) |
| **Strangler pattern** | Replacing an old system part by part | I | [Strategy to roadmap](../13-Enterprise-Transformation/01-strategy-to-roadmap.md) |
| **System of record** | The only place where a fact is changed | I | [Data](../04-Architecture-Domains/Data-Architecture/README.md) |
| **Tailoring** | Adapting the framework to the organization | T | [Preliminary](../03-Architecture-Development-Method/Preliminary-Phase/README.md) |
| **Target** | The agreed future state | T | [Capstone 7](../15-Capstone-Enterprise-Modernization/07-target-state.md) |
| **Technical debt** | Future cost caused by a present shortcut or by ageing | I | [Debt](../07-Architecture-Governance/03-decisions-exceptions-technical-debt.md) |
| **TIME model** | Tolerate, Invest, Migrate, Eliminate. From Gartner | I | [Portfolio](../13-Enterprise-Transformation/02-portfolio-and-legacy.md) |
| **Transition Architecture** | A useful state between baseline and target | T | [Phase E](../03-Architecture-Development-Method/Phase-E-Opportunities-Solutions/README.md) |
| **Value stream** | Activities that create a result for a stakeholder | T, S | [Phase B](../03-Architecture-Development-Method/Phase-B-Business-Architecture/README.md) |
| **View** | What a stakeholder sees of an architecture | T | [Views](../09-Architecture-Views-and-Modelling/01-stakeholders-viewpoints-views.md) |
| **Viewpoint** | The rules for making a kind of view | T | [Views](../09-Architecture-Views-and-Modelling/01-stakeholders-viewpoints-views.md) |
| **Work package** | Actions that achieve one or more objectives | T | [Phase E](../03-Architecture-Development-Method/Phase-E-Opportunities-Solutions/README.md) |
| **Zero Trust** | No trust because of network location. Each request is checked | I | [Security](../10-Modern-Software-Architecture/03-platforms-and-security.md) |

## Meridian identifiers

| Prefix | Meaning | Example |
|---|---|---|
| G | Goal | G1, launch in six weeks |
| WP, BW | Work package, business work item | WP5, BW1 |
| REQ, CON, ASM | Requirement, constraint, assumption | REQ-023 |
| GAP | Gap | GAP-07 |
| ADR | Decision | ADR-018 |
| STD, EXC, TD | Standard, exception, technical debt | EXC-007 |
