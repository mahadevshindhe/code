# C4 and UML

Previous: [Diagram types in practice](02-diagram-types-in-practice.md) | [Module index](README.md) | Next: [ArchiMate and TOGAF](04-archimate-and-togaf.md)

## 1. Topic overview

The **C4 model** describes software at four levels of zoom. **UML** is a standardized language with many diagram types for structure and behaviour. This note explains both, when to use each, and how they relate to TOGAF.

## 2. Why it matters

Developers often draw boxes with no agreed meaning, so two people read the same picture differently. C4 fixes this with little effort. UML gives more precision where it is really needed, such as the states of an insurance claim. You need to be able to use both without turning either into a burden.

## 3. Key concepts

### C4 levels

| Level | Shows | Audience |
|---|---|---|
| **1. System context** | The system, its users and other systems | Everyone |
| **2. Container** | Applications and data stores that make up the system | Technical people |
| **3. Component** | Main parts inside one container | Developers of that part |
| **4. Code** | Classes and their relationships | Rarely drawn by hand |

**A C4 container is not a Docker container.** It is something that must be *running* for the system to work, such as a web application, a service or a database.

### UML types worth knowing

UML has 14 diagram types. For architecture, five do most of the work **[Practice]**:

| Type | Use for |
|---|---|
| Sequence | Interaction over time |
| State machine | The life of one important object |
| Class | Domain concepts and rules |
| Component | Parts and interfaces |
| Deployment | Runtime environments |

## 4. TOGAF terminology

| Term | Relationship to TOGAF | Label |
|---|---|---|
| C4 | Not part of TOGAF. Can express application-level artifacts | [Practice] |
| UML | Separate standard from the Object Management Group. TOGAF does not require it | [Practice] |
| Software Engineering diagram | A TOGAF artifact for the internal structure of applications, where C4 or UML fits | [TOGAF] |
| Use-case diagrams | TOGAF lists business and application use-case diagrams as artifacts | [TOGAF] |

A C4 container diagram is not automatically a TOGAF artifact. It becomes one when you use it for that purpose, for example as an Application Communication diagram.

## 5. Detailed explanation

### Using C4 well

- Every box has a **name, type, technology** (from level 2) and a **short responsibility**.
- Every line has a **label** saying what it does and, from level 2, how.
- Levels 1 and 2 are enough for most teams.
- Draw level 3 only for complex or risky containers.
- Generate level 4 from the code if you need it.

C4 also defines supporting diagrams: *system landscape*, *dynamic* and *deployment*. The system landscape diagram is the closest to enterprise level, because it shows many systems together.

### Where C4 stops

C4 describes software. It has no elements for business capability, value stream, motivation or roadmap. For those, use business diagrams or ArchiMate.

### Using UML well

Take the type that solves a real problem of understanding, and only as much notation as the reader knows. A state diagram often gives the best return, because it exposes impossible or forgotten transitions.

### Which should I use?

| Situation | Choice |
|---|---|
| Explain a system to a new developer | C4 context and container |
| Clarify timing between services | UML sequence |
| Agree the life of a claim | UML state machine |
| Show how the enterprise supports a goal | ArchiMate |
| Discuss ideas at a whiteboard | Simple boxes with a legend |

## 6. Architecture diagrams

### C4 level 2: Claims containers

```mermaid
flowchart TB
    CU(["Customer<br/>[Person]"])
    AS(["Assessor<br/>[Person]"])
    subgraph SYS["Claims [Software system]"]
        WEB["Self-service web<br/>[Container: TypeScript]<br/>Reports and tracks claims"]
        DESK["ClaimsDesk<br/>[Container: Java]<br/>Assessment screens"]
        API["Claims Service<br/>[Container: Spring Boot]<br/>Claim rules and lifecycle"]
        DB[("Claims database<br/>[Container: PostgreSQL]<br/>Claims and cover summary")]
    end
    EV["Event Distribution<br/>[Software system]"]
    CU -->|"uses, HTTPS"| WEB
    AS -->|"uses, HTTPS"| DESK
    WEB -->|"calls, JSON over HTTPS"| API
    DESK -->|"calls, JSON over HTTPS"| API
    API -->|"reads and writes, SQL"| DB
    API -->|"publishes and consumes events"| EV
```

*The API gateway is left out to keep the picture simple, and this sentence tells the reader so.*

### UML state machine: a claim

```mermaid
stateDiagram-v2
    [*] --> RECEIVED
    RECEIVED --> OPEN: cover confirmed
    RECEIVED --> REVIEW: no cover found, or 15 minutes passed
    REVIEW --> OPEN: cover found
    REVIEW --> DECLINED: no cover
    OPEN --> APPROVED: assessment accepted
    OPEN --> DECLINED: assessment refused
    APPROVED --> PAID: payment confirmed
    DECLINED --> REVIEW: customer appeals
    DECLINED --> CLOSED: appeal period ends
    PAID --> CLOSED
    CLOSED --> [*]
```

## 7. Real-world enterprise example

Meridian had a data field called *status* with 23 values, and nobody could explain all of them. The Claims team drew the state diagram with two assessors in an hour. It exposed three problems:

1. **A missing path.** A declined customer could appeal, but the system had no way back. Staff created a *second claim*, which distorted the reports.
2. **Values that were not states.** "Waiting for photo" was a task, not a stage of the claim.
3. **An impossible change.** The old system allowed a move from *paid* to *open*, which nobody could justify.

The 23 values became seven states. The appeals path was in no requirements document. It appeared only because the diagram made people ask, "What can happen next?"

## 8. Java/Spring Boot implementation perspective

### From state diagram to code

```java
enum ClaimState {
    RECEIVED, REVIEW, OPEN, APPROVED, DECLINED, PAID, CLOSED;

    private static final Map<ClaimState, Set<ClaimState>> NEXT = Map.of(
            RECEIVED, Set.of(OPEN, REVIEW),
            REVIEW, Set.of(OPEN, DECLINED),
            OPEN, Set.of(APPROVED, DECLINED),
            APPROVED, Set.of(PAID),
            DECLINED, Set.of(REVIEW, CLOSED),
            PAID, Set.of(CLOSED),
            CLOSED, Set.of());

    boolean canMoveTo(ClaimState target) {
        return NEXT.get(this).contains(target);
    }
}
```

The table and the diagram can be compared line by line, so a claims manager and a developer can review the same rules.

### Diagrams from one model

Structurizr DSL describes the model once and creates several C4 views:

```text
workspace "Meridian" {
    model {
        customer = person "Customer"
        events = softwareSystem "Event Distribution"
        claims = softwareSystem "Claims" {
            web = container "Self-service web" "Reports and tracks claims" "TypeScript"
            service = container "Claims Service" "Claim rules and lifecycle" "Spring Boot"
            database = container "Claims database" "Claims and cover summary" "PostgreSQL"
        }
        customer -> web "Uses" "HTTPS"
        web -> service "Calls" "JSON over HTTPS"
        service -> database "Reads and writes" "SQL"
        service -> events "Publishes and consumes events"
    }
    views {
        systemContext claims "Context" {
            include *
            autoLayout
        }
        container claims "Containers" {
            include *
            autoLayout
        }
    }
}
```

If you rename the service once, both views change. That is the advantage of a *model* over separate drawings.

## 9. Azure/cloud implementation perspective

| C4 element | On Azure |
|---|---|
| Container | A deployment in AKS, a web app, a database |
| Deployment node | Region, zone, cluster or namespace |
| Software system you do not own | A SaaS product or an external API |
| Managed service | Usually a container if it holds *your* data or logic, such as your PostgreSQL database |

Keep logical container diagrams free of Azure sizes and network details. Put those in the deployment diagram, so that a platform change does not affect every drawing.

## 10. Architecture decisions and trade-offs

| | C4 | UML |
|---|---|---|
| **Learning effort** | Low | Moderate to high |
| **Precision** | Moderate | High, if the reader knows it |
| **Business concepts** | None | Limited |
| **Best for** | Structure at several levels | Behaviour and detailed rules |
| **Main risk** | Inconsistent boxes without discipline | Too much detail |

Using C4 for structure, with UML sequence and state diagrams for behaviour, is a practical combination. **[Practice]**

## 11. Common mistakes

- Reading a C4 container as a Docker container.
- Drawing level 3 for every service.
- Showing a message broker as one box that hides who talks to whom. Name the topics or draw the logical connection.
- Using UML symbols without knowing their meaning.
- Drawing classes for simple data objects.
- Applying C4 to business architecture.

## 12. Best practices

- Always provide levels 1 and 2.
- Include technology and responsibility in each box.
- Draw a state diagram for any entity with more than about four states.
- Keep one model with several views where possible.
- Say what you left out.

## 13. Interview questions

1. **Explain C4 in one minute.**
   Four zoom levels for software: context, containers, components and code. Each has a clear audience. Most teams need only the first two.
2. **Is UML still useful?**
   Yes, selectively. Sequence and state diagrams explain behaviour well. Full models of every class are rarely worth maintaining.
3. **How does C4 fit with TOGAF?**
   TOGAF guides the process and the content needed. C4 is one way to draw application-level content. It does not cover business architecture or roadmaps.

## 14. Certification-oriented questions

These are original study questions. The first two test general knowledge that helps you avoid confusion in the exam.

1. Which statement is correct?
   A) TOGAF replaces UML
   B) UML is a modelling language, while TOGAF is an architecture framework
   C) C4 is a phase of the ADM
   D) UML is a TOGAF deliverable
   **Answer: B.**
2. In C4, a "container" is:
   A) Always a Docker image
   B) An application or data store that needs to be running for the system to work
   C) A Kubernetes namespace
   D) A group of departments
   **Answer: B.**
3. **Scenario.** A delivery team documents its solution using C4, while the enterprise repository uses ArchiMate. An architect wants to force the team to redraw everything. What is the better approach?
   A) Require ArchiMate for all diagrams
   B) Agree how key elements map to the repository, so that each audience keeps a suitable notation
   C) Move the enterprise repository to C4
   D) Remove the team's diagrams
   **Best answer: B.**

## 15. Practical exercise

1. Draw C4 levels 1 and 2 for a system you know, with technology and responsibility in every box.
2. Choose its most important entity, and draw its states with a business colleague.
3. Compare the diagram with the code. Which transitions differ?
4. Write the allowed transitions as a table and test it.

**Check:** ask "what can happen next?" for each state. A state with no answer must be final.

## 16. Summary and key takeaways

- C4 shows software structure at the right zoom level.
- UML is strongest for behaviour.
- A state diagram often finds missing business rules.
- Neither replaces business or enterprise views.

## 17. Further reading and official references

- [C4 model: diagrams](https://c4model.com/diagrams)
- [C4 model: container](https://c4model.com/abstractions/container)
- [UML specification, Object Management Group](https://www.omg.org/spec/UML/)
- [Structurizr documentation](https://docs.structurizr.com/)
