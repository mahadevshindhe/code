# IAF Reading Notes for a Java Solution Architect

High-level notes on the **Integrated Architecture Framework (IAF)**, Capgemini's enterprise architecture framework. Reading time: about 15 minutes.

**In one sentence:** IAF splits architecture into four areas (business, information, information systems, technology infrastructure) and asks the same four questions of each (why, what, how, with what), so every technical choice can be traced back to a business reason.

| Label | Meaning |
|---|---|
| **[IAF]** | From the IAF book or the Capgemini article listed under [Sources](#sources), in simpler words |
| **[Practice]** | Advice or examples from these notes. IAF does not require it |
| **[Verify]** | Not confirmed with a primary source. Check before you rely on it |

Sections 1 to 7 are **[IAF]** unless marked otherwise. All Meridian examples are **[Practice]**.

## 1. What IAF is, and is not

| IAF is | IAF is not |
|---|---|
| A structure for architecture *content* | A fixed step-by-step process |
| A toolbox: use the parts you need | A checklist where every cell must be filled |
| Usable at enterprise, business unit and solution level | Only for enterprise-wide work |
| Independent of tools and diagram notations | A modelling language |
| Owned by Capgemini | An open standard like TOGAF |

**Out of scope on purpose:** creating the business strategy (it is an input), migration planning (shared with the engagement manager), and detailed engineering.

The architect treats a system as a **black box**: its behaviour, its quality, and how it fits its environment. The engineer works on the **white box**: its internal construction.

## 2. The whole framework in one picture

**Aspect areas** are the columns. **Abstraction levels** are the rows.

| | Business | Information | Information systems | Technology infrastructure |
|---|---|---|---|---|
| **Contextual** (why) | Shared by all four areas: vision, drivers, scope, principles, constraints | ← | ← | ← |
| **Conceptual** (what) | Business services | Information services | IS services | TI services |
| **Logical** (how) | Logical business components | Logical information components | Logical IS components | Logical TI components |
| **Physical** (with what) | Physical business components | Physical information components | Physical IS components | Physical TI components |

**Security** and **governance** form a *third dimension*. They cut across every column.

Two details that summaries often miss:

- There are **four** main areas, not three. "Business, information and technology" leaves out information systems, which is where application architecture lives.
- **Governance** here mainly means *delivering the agreed quality of service at an acceptable cost*. It does not mean an architecture review board.

## 3. The four abstraction levels

| Level | Question | You produce | Stays stable until |
|---|---|---|---|
| **Contextual** | Why are we doing this? | Drivers, objectives, scope, principles | The business direction changes |
| **Conceptual** | What is needed? | Services and how they interact | The business changes its vision and objectives |
| **Logical** | How is the ideal solution structured? | Product-independent components, and alternatives | The business model or a technology paradigm changes |
| **Physical** | With what do we build it? | Real products, standards, guidelines, specifications | Products and standards change |

The book explains this with a new city bridge:

1. **Why:** traffic jams, and a major event in two years.
2. **What:** how many cars, cyclists and boats must pass?
3. **How:** which type of bridge? Compare several.
4. **With what:** which steel and concrete?

**The main discipline: do not name a product before the physical level.** "We need Kafka" is a physical answer. The conceptual need may be "tell other systems when a claim changes".

There is no "when" level. It was debated and left out, because migration planning is not the architect's responsibility alone.

## 4. The four aspect areas

| Area | Main question | Meridian example |
|---|---|---|
| **Business** | How is the business structured, and what does it do? | Report, assess and settle a claim |
| **Information** | What information does the business need, and how is it processed? | Claim, policy and customer information, and who owns it |
| **Information systems** | Which systems support this, and how do they connect? | Claims handling, policy lookup |
| **Technology infrastructure** | What do those systems run on? | Compute, database, network |

Each area needs different skills. That is one reason for the split.

## 5. The building blocks

| Artifact | Meaning | Level |
|---|---|---|
| **Principle** | A characteristic the architecture should have, and why | Contextual |
| **Service** | An element of behaviour: *what* it does, not how | Conceptual |
| **Component** | A group of services, chosen using the principles | Logical and physical |
| **Collaboration contract** | How services or components interact: how often, how fast, how secure | Conceptual to physical |
| **Standard** | Must be followed. A *rule* is a standard with a deadline, such as a new law | Physical |
| **Guideline** | Should be followed. A waiver is needed to depart from it | Physical |
| **Specification** | How to build or configure a component | Physical |
| **View** | A selection of artifacts for one purpose or audience | Any |

An IAF "service" is not a microservice. "Assess claim" is a business service, even if a person does it on paper.

Two views matter most:

- **Interaction model:** relationships *inside* one aspect area.
- **Cross-reference:** relationships *between* aspect areas. This is how IAF provides traceability.

## 6. The key idea: define services first, then group them

Many methods decompose from the top down. IAF defines the services first and groups them afterwards.

```mermaid
flowchart LR
    P["Principles<br/>(contextual)"] --> G{"Grouping<br/>criteria"}
    S["Services<br/>(conceptual)"] --> G
    G --> A["Alternative A<br/>logical components"]
    G --> B["Alternative B<br/>logical components"]
    A --> C{"Compare and choose<br/>with stakeholders"}
    B --> C
    C --> PH["Physical components<br/>(build, buy or hire)"]
```

- **Benefit:** the first structure you draw does not limit your thinking, so real alternatives appear.
- **Cost:** a flat list of services is hard to explain. IAF uses **domains** to help, such as business units or locations. Domains are for communication only, and are not components.

**Comparing alternatives:**

| Approach | How | Use when **[Practice]** |
|---|---|---|
| **Fast track** | Score each alternative against each criterion | Low risk, or an easily reversed choice |
| **Full analysis** | Add an agreed weight to each criterion | Expensive or disputed choice |

**Contracts pass down.** If a business service must respond in 3 seconds, the book's example gives 2 seconds to the information system and leaves 1 second for the infrastructure. A non-functional requirement becomes a budget that you can trace.

## 7. How the work is run

IAF separates *content* (stable) from *process* (different every time). The process is described in an **engagement roadmap**, a reusable pattern for running one type of assignment.

| Type of work | Where to concentrate |
|---|---|
| Enterprise architecture | Contextual, conceptual and logical levels |
| Project or solution architecture | Logical and physical levels, with only enough business and information content to give context |

Security and governance were once left until the end and seen only from an IT viewpoint. Version 4 therefore built them into the main areas as artifact attributes and mandatory views. **Ask about them at the conceptual level, not after design.**

## 8. Small worked example [Practice]

Meridian Insurance is the fictional company used in the TOGAF guide. See the [Meridian landscape](../../TOGAF/TOGAF-Learning-Guide/01-Enterprise-Architecture-Fundamentals/00-meridian-landscape.md). The need: customers want to follow a claim online.

| Level | Business | Information | Information systems | Technology infrastructure |
|---|---|---|---|---|
| **Contextual** | Goal G2: 80% of service requests completed online. Principle: *each data item has one owner* | ← | ← | ← |
| **Conceptual** | Inform customer of claim progress | Provide claim status | Show status, publish status change | Run applications, deliver messages |
| **Logical** | Customer service, claims handling | Claim information, owned by Claims | Customer portal, claim status component | Application runtime, message broker |
| **Physical** | Call centre team, claims team | Claim status schema | Spring Boot service, new CustomerWeb page | Managed containers, chosen broker product |

- **Security:** customers see only their own claims.
- **Governance:** status appears within 3 seconds for 95% of requests.

**Two logical alternatives:**

| | A. CustomerWeb reads the shared database | B. Claims publishes status through its own component |
|---|---|---|
| Speed of delivery | Better | Worse |
| Fits "one owner" | No | Yes |
| Can include Northway claims later | Difficult | Possible |

B is chosen, and the reason traces back to a principle and goal G2. That record is worth more than the diagram.

## 9. IAF beside other frameworks

| Framework | Main strength | With IAF |
|---|---|---|
| **TOGAF** | Process (ADM) and governance | They fit together: TOGAF for the process, IAF for the content. Large parts of the TOGAF 9 content framework were based on IAF **[IAF]** |
| **Zachman** | Classification by six questions and by audience | Similar grid idea. IAF adds services, components and contracts |
| **ArchiMate** | Modelling language | Can be used to draw IAF content |
| **C4** | Software diagrams | Useful for logical and physical information systems views |

Except where marked, this table is **[Practice]**. See also [EA frameworks compared](../../TOGAF/TOGAF-Learning-Guide/02-TOGAF-Framework-Overview/01-ea-frameworks-compared.md).

**Should you learn it? [Practice]** Learn it in depth if you work with Capgemini or a client that uses it. Otherwise TOGAF is the more widely recognized choice, and these IAF habits are worth borrowing:

- Separate what, how and with what.
- Define services before components.
- Always compare alternatives.
- Trace every decision to a principle.

## 10. Strengths, limits and common mistakes

| Strengths | Limits |
|---|---|
| Clear trace from business to technology | Not prescriptive, so harder for beginners |
| Covers non-functional needs through contracts | Many services are hard to visualize |
| Works at several scales | Less public material than TOGAF |
| Gives teams a common language | Controlled by one company |

**Common mistakes [Practice]:**

- Filling every cell because the grid has a space for it.
- Naming products at the conceptual or logical level.
- Presenting only one alternative.
- Confusing *domains* (for communication) with *components* (for structure).
- Drawing each column separately, with no cross-references.

## 11. Short history

| Date | Event |
|---|---|
| 1993 | Development starts at Capgemini |
| 1994 | Version 1, starting from infrastructure |
| 1998 | Version 2, full support for information systems |
| 2000 | Version 3, adds Ernst & Young best practices |
| 2006 | Version 4, completes the framework |
| 2009 | Version 4.5, the basis for the book and these notes |

**[Verify]** Wikipedia gives 1996 for the first version, and says IAF is now in its 6th edition, with *sustainability* as an additional domain. These notes do not cover changes after version 4.5.

## 12. Check yourself

1. Which aspect area is missing from "business, information and technology"?
2. At which level may you first name PostgreSQL?
3. What is the difference between a domain and a component?
4. Which view gives traceability between aspect areas?
5. Why define services before grouping them?

<details>
<summary>Answers</summary>

1. Information systems.
2. Physical.
3. A domain groups services so that people can understand them. A component groups services using the architecture principles, and gives the solution its structure.
4. The cross-reference.
5. It keeps *what* separate from *how*, so you can compare different groupings fairly.

</details>

## Sources

- van 't Wout, Waage, Hartman, Stahlecker and Hofman, [*The Integrated Architecture Framework Explained*](https://link.springer.com/10.1007/978-3-642-11518-9) (Springer, 2010). The main reference. These notes use the free samples: [front matter and chapter 1](https://content.e-bookshelf.de/media/reading/L-2676962-ea1b01ce9d.pdf), and [chapter 2](https://beckassets.blob.core.windows.net/product/readingsample/262173/9783642115172_excerpt_001.pdf)
- Andrew Macaulay, [Enterprise Architecture Design and the Integrated Architecture Framework](https://msdn2.microsoft.com/aa480017) (2004). A short overview, based on version 3
- [Integrated Architecture Framework, Wikipedia](https://en.wikipedia.org/wiki/Integrated_Architecture_Framework). Used only for the [Verify] items

**Read next:** chapter 2 of the book (free), then chapter 3 for the artifacts in each area.

These notes are independent, and paraphrase the sources rather than reproduce them.
