# ArchiMate and TOGAF

Previous: [C4 and UML](03-c4-and-uml.md) | [Module index](README.md)

## 1. Topic overview

ArchiMate is a modelling language for Enterprise Architecture, published by The Open Group. This note explains its main ideas, the changes in version 4, and how it works with TOGAF.

> **Version note.** The Open Group has published **ArchiMate 4**. Most books, courses, tools and existing models still use **3.x**, so you need to recognize both. This note teaches the shared ideas first, then the differences. Details of version 4 here come from the announcement and articles by tool vendors, not from the licensed specification.

## 2. Why it matters

C4 can show that Claims Service uses a database. It cannot show that the service supports a *capability*, needed for a *goal*, set by a *stakeholder*, and delivered by a *work package*. ArchiMate can show that whole chain in one language. This is its main value to an Enterprise Architect.

## 3. Key concepts

### Three kinds of element

ArchiMate is easier once you see that it works like a sentence:

| Aspect | Like a | Example |
|---|---|---|
| **Active structure** | Subject: who or what acts | Assessor, Claims Service |
| **Behaviour** | Verb: what is done | Assess claim |
| **Passive structure** | Object: what is acted on | Claim |

> *Assessor* (active) performs *Assess claim* (behaviour) on *Claim* (passive).

### Areas of the language

| Area | Contains |
|---|---|
| **Motivation** | Stakeholder, driver, goal, outcome, principle, requirement |
| **Strategy** | Capability, resource, value stream, course of action |
| **Business** | Actors, business objects, products |
| **Application** | Application components, data objects |
| **Technology** | Nodes, devices, system software, artifacts |
| **Implementation and Migration** | Work package, deliverable, plateau |

## 4. TOGAF terminology

ArchiMate and TOGAF come from the same organization but are separate standards.

| TOGAF | ArchiMate | Match |
|---|---|---|
| Business capability | Capability | Close |
| Value stream | Value stream | Close |
| Application component | Application component | Close |
| Data entity | Data object, or business object for the business view | Approximate |
| Work package | Work package | Close |
| Transition Architecture | Plateau | Approximate |
| Gap | Gap element in 3.x. Modelled as an assessment in version 4 | Differs by version |
| Phase | No equivalent | ArchiMate has no method |

These matches are a study aid **[Practice]**.

## 5. Detailed explanation

### Main relationships

| Relationship | Meaning | Example |
|---|---|---|
| **Assignment** | Performs or is responsible for | Claims Service → registering claims |
| **Realization** | Makes something more abstract real | Claims Service → Claims Intake capability |
| **Serving** | Provides its function to another | Claims Service → Self-service |
| **Access** | Reads or writes | Registering claims → Claim |
| **Influence** | Affects a motivation element | Online intake → Goal G2 |
| **Triggering** | Causes, in time | Report → Assess |
| **Flow** | Transfers something | Claims → Payment |
| **Aggregation** | Groups parts | Claims → Intake, Assessment |
| **Specialization** | Is a kind of | Motor claim → Claim |

**Serving points towards the user.** In C4, an arrow usually goes from the caller to the service it calls. In ArchiMate, serving goes from the provider to the consumer. The same two boxes can therefore have arrows in opposite directions, and both be correct.

### What changed in version 4

| Topic | 3.2 | Version 4 | Support |
|---|---|---|---|
| **Structure** | Business, Application and Technology *layers* | The same areas are called *domains* | Two vendor articles |
| **Behaviour** | Separate Business, Application and Technology process, function, service and event | Shared concepts, such as one *Process*, in a *Common Domain* | Two vendor articles |
| **Role and collaboration** | Tied to a layer | Generic | Two vendor articles |
| **Interactions** | Three interaction elements | Removed. Use a process with its participants | Two vendor articles |
| **Contract, constraint, gap, representation** | Separate elements | Removed, and expressed with other concepts | Two vendor articles |
| **Relationship multiplicity** | Not available | Minimum and maximum at each end | Two vendor articles |
| **Composition** | Available | One article says it is no longer in the core set | One source only **[Verify]** |

Bizzdesign reports a reduction from 60 concepts to 42. The Open Group describes the release as having strong user-level compatibility.

**Why "domain" instead of "layer"?** Many people read the layers as a strict hierarchy, or as conceptual, logical and physical levels. Neither was intended.

### What to do now

| Your situation | Suggested approach **[Practice]** |
|---|---|
| Learning from the beginning | Learn the shared ideas, and use version 4 names where your tool supports them |
| Existing 3.x models | Do not convert in haste. Check tool support and the official conversion guidance |
| Preparing for ArchiMate certification | Confirm which version the exam uses **[Verify]** |
| Preparing for TOGAF certification | ArchiMate notation is not the focus. Know that it is separate |

### Using it with the ADM

| ADM phase | Useful ArchiMate content |
|---|---|
| Preliminary, A | Motivation: stakeholders, drivers, goals, principles |
| B | Strategy and Business |
| C | Application, with data objects |
| D | Technology |
| E, F | Implementation and Migration: work packages, plateaus |
| G, H | Update the models, and check requirements |

## 6. Architecture diagrams

Mermaid has no ArchiMate notation, so this drawing uses plain boxes. It shows the *structure* of an ArchiMate model, not its official symbols.

```mermaid
flowchart BT
    subgraph T["Technology"]
        N["Node<br/>AKS cluster"]
    end
    subgraph A["Application"]
        C["Application component<br/>Claims Service"]
        D["Data object<br/>Claim"]
    end
    subgraph B["Behaviour and business"]
        P["Process<br/>Register claim"]
    end
    subgraph S["Strategy"]
        K["Capability<br/>Claims Intake"]
    end
    subgraph M["Motivation"]
        G["Goal G2<br/>80% of requests online"]
    end
    W["Work package<br/>WP5"]
    N -->|"serves"| C
    C -->|"assigned to"| P
    P -->|"accesses"| D
    P -->|"realizes"| K
    K -->|"influences"| G
    W -->|"realizes"| C
```

Read upwards and you get a sentence: *the cluster serves Claims Service, which performs claim registration, which realizes the Claims Intake capability, which influences goal G2.* That sentence is why the model is worth having.

## 7. Real-world enterprise example

Meridian used C4 in delivery teams and had no enterprise model. When the CFO asked, "What would we lose if we delayed WP2?", the answer took a week of meetings.

The architects then built a small ArchiMate model:

| They modelled | They left to other tools |
|---|---|
| Goals, capabilities, applications, main data objects, work packages | Classes, APIs, servers, detailed processes |
| About 80 elements | Everything else |

The question became a path through the model: WP2 → Customer Service → Customer Information → goal G2, with WP5 and WP6 depending on it. The next similar question took minutes.

**The model stayed behind the scenes.** The CFO received a one-page summary in plain words. Early on, an architect had shown the ArchiMate diagram itself in a board meeting, and the discussion had turned to what the symbols meant.

**Version decision.** The model was in 3.2 when version 4 appeared. Meridian waited for its tool to support conversion. It stopped using interaction elements and separate constraint elements in new work, so that later conversion would be easier.

## 8. Java/Spring Boot implementation perspective

| Java or Spring item | ArchiMate concept |
|---|---|
| Spring Boot application | Application component |
| REST API | Application interface |
| Operation offered to consumers | Service |
| Domain entity | Data object |
| Domain event | Event, or data object for its content |
| JAR file or container image | Artifact |
| JVM or application server | System software |

Stop at the application component in the enterprise model. Modelling classes or packages in ArchiMate duplicates the code, and it will be out of date within a week. Link instead to the team's C4 diagram.

## 9. Azure/cloud implementation perspective

| Azure item | ArchiMate concept |
|---|---|
| AKS cluster | Node |
| Kubernetes, PostgreSQL engine | System software |
| Virtual network | Communication network |
| Region | Location |
| Event Hubs, as offered to teams | Service |
| Container image | Artifact |

Managed services can be modelled in more than one way. Choose one convention, write it down and apply it everywhere. Consistency matters more than finding the perfect element.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| ArchiMate or informal diagrams | Consistent and searchable against quick and familiar |
| Full language or a subset | Expressive against easy to learn. Begin with 10 to 15 element types |
| Model first or draw when needed | Supports analysis, but costs maintenance |
| Move to version 4 now or later | Simpler language against tool support and training |

## 11. Common mistakes

- Treating ArchiMate as part of TOGAF, or as required by it.
- Showing ArchiMate notation to executives.
- Reading serving arrows as calls.
- Modelling everything, at every level.
- Letting each architect choose elements differently.
- Assuming that a course or tool uses the latest version.

## 12. Best practices

- State the ArchiMate version in every model.
- Agree on a small subset with examples.
- Read each relationship aloud as a sentence. If it sounds wrong, it probably is.
- Name behaviour with verbs, and structure with nouns.
- Build models to answer questions, and present the answers simply.

## 13. Interview questions

1. **How do TOGAF and ArchiMate relate?**
   TOGAF gives the method, content guidance and governance. ArchiMate gives a language for modelling the content. You can use either without the other, but they work well together.
2. **When would you use ArchiMate instead of C4?**
   When I need to connect goals, capabilities, applications, technology and change. C4 is better for explaining one software system to developers.
3. **What do you know about ArchiMate 4?**
   It simplifies the language: domains instead of layers, shared behaviour concepts, fewer elements and relationship multiplicity. I would plan any move around tool support and the value of converting existing models.

## 14. Certification-oriented questions

These are original study questions about the relationship between the standards.

1. Which statement is correct?
   A) ArchiMate is a chapter of the TOGAF Standard
   B) ArchiMate is a modelling language that can be used with TOGAF
   C) TOGAF requires all diagrams to use ArchiMate
   D) ArchiMate defines the ADM phases
   **Answer: B.**
2. Which ArchiMate area best supports the drivers and goals established in Phase A?
   A) Technology  B) Motivation  C) Implementation and Migration  D) Application
   **Answer: B.**
3. **Scenario.** An organization adopting TOGAF has architects who know UML and a tool that supports UML only. Management asks whether TOGAF work must wait until ArchiMate is adopted. What is the best answer?
   A) Yes, because TOGAF depends on ArchiMate
   B) No. Select notations that meet stakeholder concerns, and consider ArchiMate later if it adds value
   C) Use no diagrams for now
   D) Replace the tool immediately
   **Best answer: B.**

## 15. Practical exercise

1. Write five sentences about a system in the form *subject, verb, object*.
2. Label each part as active structure, behaviour or passive structure.
3. Connect one technology to one business goal using named relationships. Read the chain aloud.
4. Build the chain in a modelling tool such as Archi.
5. Explain the result to a business colleague without showing the diagram.

**Check:** record which ArchiMate version your tool uses. Which elements in your model would change in version 4?

## 16. Summary and key takeaways

- TOGAF is a method, and ArchiMate is a language.
- Its value is the chain from goal to technology.
- Think in sentences: subject, verb, object.
- Version 4 simplifies the language, but 3.x remains common.

## 17. Further reading and official references

- [ArchiMate 4 announcement, The Open Group](https://www.opengroup.org/The-Open-Group-Announces-ArchiMate%C2%AE-4-Specification)
- [The Motivation for Changes in the ArchiMate 4 Specification (W262)](https://publications.opengroup.org/w262)
- [ArchiMate library, The Open Group](https://publications.opengroup.org/archimate-library)
- [What changed in ArchiMate 4, Bizzdesign](https://bizzdesign.com/blog/archimate-4-changes) (vendor article by a contributor to the change paper)
- [What's new in ArchiMate 4, Visual Paradigm](https://guides.visual-paradigm.com/whats-new-in-archimate-4-evolution-of-enterprise-architecture/) (vendor article)
- [Archi, an open-source modelling tool](https://www.archimatetool.com/)

---

**You have finished Level 3.** Return to the [roadmap](../00-Learning-Roadmap/README.md) and try the exit check: for any diagram you draw, name the stakeholder and the concern it addresses.
