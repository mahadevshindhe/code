# Diagram Types in Practice

Previous: [Stakeholders, viewpoints and views](01-stakeholders-viewpoints-views.md) | [Module index](README.md) | Next: [C4 and UML](03-c4-and-uml.md)

## 1. Topic overview

This note shows eight common diagram types, all describing Meridian's Claims solution. Seeing one system from eight angles makes it clear what each type reveals, and what it hides.

## 2. Why it matters

Choosing the wrong type wastes effort. A deployment diagram cannot explain a business process, and a sequence diagram cannot show cost or ownership. With a clear picture of what each does well, you can choose in seconds.

## 3. Key concepts

| Type | Best question | Main audience |
|---|---|---|
| **Context** | What is inside, and what is outside? | Everyone |
| **Business architecture** | Who does what, and in what order? | Business |
| **Application communication** | Which applications exchange what? | Architects |
| **Data flow** | Where does the data go? | Security, privacy |
| **Sequence** | What happens, step by step? | Developers |
| **Component** | How is this application structured? | Developers |
| **Deployment** | What runs where? | Operations |
| **Infrastructure** | How are networks and zones arranged? | Platform, security |

## 4. TOGAF terminology

| Diagram here | Related TOGAF artifact | Label |
|---|---|---|
| Context | Solution Concept or Project Context diagram, depending on use | [TOGAF] |
| Business architecture | Process Flow, Value Stream Map, Business Footprint | [TOGAF] |
| Application communication | Application Communication diagram | [TOGAF] |
| Data flow | Data Dissemination and Data Security diagrams answer similar questions | [TOGAF] |
| Deployment and infrastructure | Environments and Locations, Platform Decomposition, Networked Computing/Hardware | [TOGAF] |
| Sequence, component | UML diagram types | [Practice] |

The matches are approximate. TOGAF describes the *purpose* of its artifacts and does not require a particular drawing style.

## 5. Detailed explanation

### Rules that improve any diagram

1. **One level of detail.** Do not mix departments and database tables.
2. **Label every arrow** with a verb or the data carried.
3. **Say what the direction means:** who calls, or where the data moves? These can be opposite.
4. **Explain each symbol** that is not obvious.
5. **Keep to about 15 boxes.** Beyond that, split the diagram. **[Practice]**

### The arrow problem

If Claims *reads* from Policy, the call goes from Claims to Policy, but the data moves from Policy to Claims. Both drawings are valid. A drawing that does not say which it uses will be misread.

### Keeping diagrams alive

Diagrams written as text, such as Mermaid, can be reviewed and versioned with the code. They give less control over layout. For a board presentation, a carefully drawn picture may still be the better choice.

## 6. Architecture diagrams

### 1. Context: what is inside and outside?

```mermaid
flowchart LR
    CU(["Customer"]) -->|"reports a claim"| CL["Claims solution"]
    BR(["Broker"]) -->|"checks status"| CL
    AS(["Assessor"]) -->|"assesses"| CL
    PO["Policy"] -->|"cover information"| CL
    CL -->|"approved payments"| PP["Payment provider"]
```

*Arrows show who starts the action or supplies the information. The solution is one box on purpose.*

### 2. Business process: who does what?

```mermaid
flowchart LR
    subgraph Customer
        A["Report claim"]
    end
    subgraph Claims["Claims staff"]
        B{"Cover<br/>confirmed?"} -->|Yes| C["Assess"]
        B -->|No| D["Review<br/>manually"]
        D -->|"cover found"| C
        D -->|"no cover"| X["Decline"]
        C --> E{"Above<br/>limit?"}
        E -->|No| F["Approve"]
    end
    subgraph Senior["Senior assessor"]
        G["Second<br/>approval"]
    end
    A --> B
    E -->|Yes| G
```

*No system appears. A claims manager can correct this drawing.*

### 3. Application communication: which applications exchange what?

```mermaid
flowchart LR
    SS["Self-service"] -->|"HTTPS, claims API"| CS["Claims Service"]
    BP["BrokerPortal"] -->|"HTTPS, status API"| CS
    CS -->|"claim events"| ES["Event stream"]
    ES -->|"cover events"| CS
    PO["Policy"] -->|"cover events"| ES
```

*Solid arrows show the direction in which requests or events are sent.*

### 4. Data flow: where does personal data go?

```mermaid
flowchart LR
    CU(["Customer"]) -->|"name, contact, description"| CS
    subgraph TB1["Trust boundary: Claims"]
        CS["Claims Service"] -->|"full record"| DB[("Claims database")]
    end
    CS -->|"claim ID and status only"| ES["Event stream"]
    subgraph TB2["Trust boundary: Analytics"]
        WH[("Warehouse")]
    end
    ES -->|"no direct identifiers"| WH
    CS -->|"payee and amount"| PP["Payment provider"]
```

*This is the best drawing for a threat-modelling session. Each boundary crossing needs a control.*

### 5. Sequence: what happens when a submission is repeated?

```mermaid
sequenceDiagram
    participant S as Self-service
    participant C as Claims Service
    participant D as Claims database
    S->>C: Submit claim, key K1
    C->>D: Insert claim and key K1
    D-->>C: Saved
    Note over S,C: The reply is lost
    S->>C: Submit claim again, key K1
    C->>D: Insert with key K1
    D-->>C: Key already exists
    C->>D: Read original receipt
    D-->>C: CLM-1001
    C-->>S: CLM-1001, no duplicate
```

*Sequence diagrams are most useful for failures. The normal path is usually obvious.*

### 6. Component: how is the application structured?

```mermaid
flowchart TB
    subgraph CS["Claims Service"]
        IN["Intake"] --> CORE["Claim lifecycle"]
        AS["Assessment"] --> CORE
        CORE --> OUT["Event publishing"]
        COV["Cover summary"] --> CORE
    end
    API["REST API"] --> IN
    API --> AS
    EV["Cover events"] --> COV
```

*Arrows point to what a module depends on or feeds. It shows modules, not classes.*

### 7. Deployment: what runs where?

```mermaid
flowchart TB
    subgraph R1["Primary region"]
        subgraph Z1["Zone 1"]
            P1["Claims pods x2"]
            D1[("Database<br/>primary")]
        end
        subgraph Z2["Zone 2"]
            P2["Claims pods x2"]
            D2[("Database<br/>standby")]
        end
        subgraph Z3["Zone 3"]
            P3["Claims pods x2"]
        end
    end
    subgraph R2["Second region"]
        D3[("Database<br/>replica")]
    end
    P1 --> D1
    P2 --> D1
    P3 --> D1
    D1 -->|"synchronous"| D2
    D1 -->|"asynchronous"| D3
```

*The six pods match the capacity calculation in the [Technology Architecture](../04-Architecture-Domains/Technology-Architecture/README.md) note.*

### 8. Infrastructure: how are networks arranged?

```mermaid
flowchart LR
    IN["Internet"] --> W["Firewall"]
    subgraph HUB["Hub network: platform team"]
        W
        FW["Exit control"]
        VPN["Private link to<br/>on-premises"]
    end
    subgraph SP["Spoke network: Claims"]
        AK["AKS subnet"]
        PE["Private endpoint subnet"]
    end
    W --> AK
    AK --> PE
    AK --> FW
    AK --> VPN
```

*It shows ownership as well as connections. The board does not need it. The network team does.*

## 7. Real-world enterprise example

Meridian's privacy officer had approved the application communication diagram. Two months later the *data flow* diagram was drawn, and it raised an immediate question: free-text claim descriptions were included in events. Customers often write medical details there.

Nothing had been hidden. The first diagram simply said "claim events", because its purpose was to show connections, not content. The event was reduced to an identifier and status before release.

The lesson is that approval of one view does not mean approval of concerns that the view cannot show.

## 8. Java/Spring Boot implementation perspective

| Diagram | Can be produced from |
|---|---|
| Component | Spring Modulith |
| Sequence | Distributed traces, for real calls |
| Application communication | Trace-based service map |
| Data model | Database schema tools |
| Deployment | Kubernetes and infrastructure definitions |
| Context, business process, data flow | People. These need meaning that code does not hold |

Draw by hand what expresses purpose. Generate what expresses fact.

## 9. Azure/cloud implementation perspective

- Use Microsoft's official architecture icons, together with a text label.
- Show regions, zones and network boundaries as containers, because they define what fails and what is exposed.
- Separate the *logical* cloud view (what is needed) from the *physical* one (which services and sizes).
- Mark what is shared and what belongs to the workload, since that shows who to call.

A page full of icons with no arrows is an inventory, not an architecture.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Text-based or drawn diagrams | Easy to version against better control of layout |
| Generated or handmade | Always accurate against showing intention |
| Detailed or simple | Precise for builders against clear for decision-makers |
| Colour coding | Quick to read, but not for everyone. Add labels or shapes as well |

## 11. Common mistakes

- Unlabelled arrows.
- Showing only the successful path.
- Mixing current and target state without marking them.
- Using a sequence diagram with 15 participants.
- Relying on colour alone for meaning.
- Keeping an outdated diagram because it looks good.

## 12. Best practices

- Always start with a context diagram.
- Write one sentence below each diagram that says what to notice.
- Mark elements as *existing*, *new*, *changed* or *removed*.
- Use sequence diagrams for failure and timing.
- Review diagrams in the same change as the code.

## 13. Interview questions

1. **Which diagrams do you draw for a new solution?**
   Always a context diagram and a container or application view. Then I choose by risk: data flow for sensitive data, sequence for complex interaction, deployment for high availability.
2. **How do you keep diagrams up to date?**
   Keep few, store them as text with the code, generate the factual ones, and delete those nobody uses.
3. **Draw your current system in five minutes.**
   Begin with users and external systems, add the main applications, label the arrows, then ask which concern to explore.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which diagram is most suitable for showing which applications exchange information?
   A) Functional Decomposition  B) Application Communication  C) Value Chain  D) Organization Decomposition
   **Answer: B.**
2. What does TOGAF say about notation?
   A) UML is mandatory
   B) ArchiMate is mandatory
   C) No single notation is mandatory
   D) Diagrams are not permitted without a tool
   **Answer: C.**
3. **Scenario.** Operations asks how the service behaves when a zone fails. The architect has an application communication diagram. What is the best response?
   A) Explain it verbally using the existing diagram
   B) Provide a view of deployment across zones that shows failover, since this addresses the concern
   C) Say that the cloud provider handles it
   D) Add zones to every existing diagram
   **Best answer: B.**

## 15. Practical exercise

1. Choose one system and draw its context diagram in five minutes.
2. Draw a data flow diagram, and mark each trust boundary.
3. Draw a sequence for one *failure*.
4. Compare your drawings. What did the second and third reveal that the first hid?
5. Ask a colleague to explain your arrows. Correct any that they misread.

**Check:** if every arrow in step 2 says "data", name the actual fields.

## 16. Summary and key takeaways

- Each diagram type answers one kind of question.
- Label arrows, and say what direction means.
- Data flow diagrams find privacy problems that others miss.
- Generate facts, and draw intentions.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*, on artifacts by phase
- [Mermaid documentation](https://mermaid.js.org/)
- [Azure architecture icons](https://learn.microsoft.com/azure/architecture/icons/)
- [OWASP: Threat modeling](https://owasp.org/www-community/Threat_Modeling)
