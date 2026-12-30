# Content Framework and Metamodel

Previous: [Deliverables, artifacts and building blocks](01-deliverables-artifacts-building-blocks.md) | [Module index](README.md) | Next: [Key deliverables](03-key-deliverables.md)

## 1. Topic overview

The **content framework** organizes the work products of architecture. The **metamodel** defines the types of things you describe, such as capabilities and applications, and the relationships allowed between them. Catalogs, matrices and diagrams are views of the information stored in that model.

## 2. Why it matters

Imagine that a security flaw is found in an old database version. Which customers and business services are at risk? With separate drawings, that takes weeks of asking. With connected information, it is a query. The metamodel is what makes the connection possible.

## 3. Key concepts

- **Entity:** a type of thing, such as *Application Component*.
- **Instance:** one actual thing, such as *PolicyCore*.
- **Relationship:** a defined connection, such as "Application Component *realizes* Application Service".
- **Attribute:** a property, such as owner or support end date.

If you know relational databases, the metamodel is the *schema* for architecture information. Catalogs are tables, matrices are join tables, and diagrams are queries drawn as pictures.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Content Framework | A structure for the products of architecture work | [TOGAF] |
| Metamodel | A model that describes the entities used in architecture, their characteristics and relationships | [TOGAF] |
| Catalog, matrix, diagram | The three forms of artifact | [TOGAF] |
| Enterprise Metamodel | The 10th Edition's name for the metamodel, tailored by each organization | [Verify] |
| Content Metamodel | The name used in TOGAF 9.x | [TOGAF] |

## 5. Detailed explanation

### Main entities by domain

A selection, not the full official list:

| Domain | Entities |
|---|---|
| **Motivation and strategy** | Driver, Goal, Objective, Course of Action, Measure |
| **Business** | Business Capability, Value Stream, Organization Unit, Actor, Role, Function, Process, Business Service, Event, Product |
| **Data** | Data Entity, Logical Data Component, Physical Data Component |
| **Application** | Application Service, Logical Application Component, Physical Application Component |
| **Technology** | Technology Service, Logical Technology Component, Physical Technology Component |
| **General** | Principle, Requirement, Constraint, Assumption, Gap, Work Package, Location |

Data, application and technology share a pattern: *logical* describes the need, and *physical* describes the implementation. This matches ABB and SBB thinking.

### Catalogs

| Catalog | Useful for |
|---|---|
| Principles | Guiding decisions |
| Business Capabilities | Planning and investment |
| Application Portfolio | Rationalization and lifecycle |
| Interface | Impact of change |
| Data Entity/Data Component | Ownership |
| Technology Standards | What teams may use |
| Requirements | Traceability |

### Matrices

| Matrix | Reveals |
|---|---|
| Capability/Organization | Missing or shared ownership |
| Value Stream/Capability | Where poor capability harms customers |
| Application/Function | Duplicate or missing support |
| Application/Data | Several systems writing the same data |
| Application/Technology | Risk from ageing technology |

A matrix is most useful for its **empty rows, empty columns and crowded cells**. An application that supports no function may be ready to retire. A function with four applications deserves a question.

### Diagrams

| Diagram | Main audience |
|---|---|
| Business Capability Map | Executives |
| Value Stream Map | Business leaders |
| Solution Concept | Sponsors |
| Application Communication | Architects and delivery teams |
| Data Dissemination | Data owners and security |
| Environments and Locations | Operations |
| Project Context, Benefits | Portfolio managers |

### Tailoring the metamodel

Do not adopt every entity. Start from the questions you must answer:

| Question | Entities needed |
|---|---|
| What supports this capability? | Capability, Application |
| What fails if this technology is unsupported? | Application, Technology, support date |
| Who approves access to this data? | Data Entity, Owner |

Three or four entity types answer many important questions. Add more only when a real question needs them.

## 6. Architecture diagrams

A minimal metamodel, tailored for Meridian:

```mermaid
erDiagram
    GOAL ||--o{ CAPABILITY : "is supported by"
    ORG_UNIT ||--o{ CAPABILITY : owns
    CAPABILITY }o--o{ APPLICATION : "is enabled by"
    APPLICATION }o--o{ DATA_ENTITY : "reads or writes"
    APPLICATION }o--o{ TECHNOLOGY : "runs on"
    REQUIREMENT }o--o{ APPLICATION : constrains
    WORK_PACKAGE }o--o{ APPLICATION : changes
```

This is a local simplification. The official metamodel is larger and separates logical from physical components.

## 7. Real-world enterprise example

### The question that proved the value

In an audit, Meridian was asked: *"Which business capabilities depend on software that will be unsupported within 12 months?"*

At first, three people spent two weeks on the answer. After the catalogs were connected, it became a simple path:

> Technology (support date) → Application → Capability → Owner

| Technology | Application | Capability | Owner |
|---|---|---|---|
| Java 8 application server | PolicyCore | Policy Administration, Quotation | Policy Operations |
| Java 8 application server | ClaimsDesk | Claims Assessment | Head of Claims |
| Older SQL Server | Northway Motor | Policy Administration, Claims Assessment | Northway unit |

The result was shown to the board in business terms. It secured funding for WP3 far more easily than "we need to upgrade Java" had.

### What Meridian chose not to model

Processes at step level, individual servers and every interface field. Those change too quickly, and other tools already hold them.

## 8. Java/Spring Boot implementation perspective

If the information is structured, you can test it. This small check finds broken references and orphans:

```java
record Application(String name, String owner, Set<String> capabilities) {}

final class LandscapeCheck {

    static List<String> findProblems(Set<String> knownCapabilities,
                                     List<Application> applications) {
        List<String> problems = new ArrayList<>();
        Set<String> supported = new HashSet<>();
        for (Application app : applications) {
            if (app.owner() == null || app.owner().isBlank()) {
                problems.add(app.name() + " has no owner");
            }
            if (app.capabilities().isEmpty()) {
                problems.add(app.name() + " supports no capability");
            }
            for (String capability : app.capabilities()) {
                if (knownCapabilities.contains(capability)) {
                    supported.add(capability);
                } else {
                    problems.add(app.name() + " refers to unknown capability " + capability);
                }
            }
        }
        knownCapabilities.stream()
                .filter(c -> !supported.contains(c))
                .sorted()
                .forEach(c -> problems.add(c + " has no application"));
        return problems;
    }
}
```

Run in a pipeline over files that teams maintain beside their code, this keeps the catalog honest. Not every finding is an error: a capability may properly be manual.

## 9. Azure/cloud implementation perspective

Azure already holds part of your catalog:

| Information | Source |
|---|---|
| Running resources | Azure Resource Graph |
| Owner and capability | Tags |
| Dependencies | Application Insights application map |
| Data assets | Microsoft Purview |

Collect these facts automatically, and use people for what no tool can know: business purpose, ownership and intention. Agree on a small set of tags that match your metamodel names, such as `capability` and `owner`.

## 10. Architecture decisions and trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Storage | **EA tool:** relationships, impact analysis, but cost and training | **Files or spreadsheets:** easy start, harder to connect |
| Model size | **Small:** current, limited answers | **Large:** powerful, expensive to maintain |
| Who maintains it | **Central team:** consistent, distant from facts | **Teams:** accurate, uneven quality |
| Official or own names | **TOGAF names:** easy to share | **Local names:** easy for staff to understand |

## 11. Common mistakes

- Filling in every catalog because TOGAF lists it.
- Drawing diagrams with no shared data behind them.
- Buying a tool before deciding which questions matter.
- Mixing levels, such as a capability connected directly to a server.
- Keeping facts by hand that a system could supply.
- Leaving records without an owner or review date.

## 12. Best practices

- Begin with three questions that leaders really ask.
- Use a stable identifier for each item.
- Store information once, and create views from it.
- Show the date of the last review.
- Delete information nobody has used in a year.

## 13. Interview questions

1. **What is a metamodel, in simple terms?**
   The schema for architecture information: which types of things we record, and how they may connect. It lets us answer impact questions across domains.
2. **How do you keep an architecture repository current?**
   Record less, automate facts, put ownership with teams, test the data, and use it in real decisions so that errors are noticed.
3. **Which TOGAF artifacts would you produce for a medium-sized project?**
   Choose by decision: perhaps a solution concept diagram, an application communication diagram, an application/data matrix and a requirements catalog. Explain why you left out the others.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which form of artifact shows relationships between two types of entities in a grid?
   A) Catalog  B) Matrix  C) Diagram  D) Deliverable
   **Answer: B.**
2. The metamodel mainly provides:
   A) A project plan
   B) A definition of architecture entities and their relationships
   C) A list of approved vendors
   D) A set of user interface standards
   **Answer: B.**
3. **Scenario.** A new team plans to complete every TOGAF artifact before discussing any project. The sponsor is losing patience. What is the best advice?
   A) Continue, because completeness is required
   B) Select artifacts that address stakeholder concerns and support current decisions
   C) Stop producing artifacts
   D) Ask for a larger team
   **Best answer: B.** The framework is intended to be tailored.

## 15. Practical exercise

1. Write three questions your leadership asks about technology.
2. Mark the entities and relationships each one needs.
3. Draw the smallest metamodel that answers all three.
4. Fill it with real data for ten applications.
5. Answer the questions using only that data.

**Check:** time step 5. If it still depends on asking colleagues, a relationship is missing.

## 16. Summary and key takeaways

- The metamodel is the schema. Artifacts are views of its data.
- Catalogs list, matrices relate and diagrams show.
- Gaps in a matrix are often the most valuable finding.
- Model only what answers a real question.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*
- [Metadata Management (G234)](https://publications.opengroup.org/guides/togaf/g234)
- [Azure Resource Graph overview](https://learn.microsoft.com/azure/governance/resource-graph/overview)
