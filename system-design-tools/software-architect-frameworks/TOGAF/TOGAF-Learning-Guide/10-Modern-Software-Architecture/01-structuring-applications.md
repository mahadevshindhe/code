# Structuring Applications

[Module index](README.md) | Next: [Connecting systems](02-connecting-systems.md)

## 1. Topic overview

This note covers seven styles about *structure*. Three concern the number of deployable units: **monolith**, **modular monolith** and **microservices**. **Service-oriented architecture** concerns sharing business services across an enterprise. **Domain-Driven Design** finds boundaries. **Hexagonal** and **clean architecture** arrange the code inside them.

## 2. Why it matters

Structure decides how much must change together. If a small product change needs a coordinated release of everything, the business feels it as slowness. If a small team must run 30 services, the business feels it as cost. Enterprise architects seldom draw class diagrams, but they do decide which boundaries the whole organization must live with.

## 3. Key concepts

- **Module:** a part with a clear purpose and a limited public interface.
- **Deployable unit:** something released and run on its own.
- **Coupling:** how much a change in one part forces a change in another.
- **Cohesion:** how strongly the contents of one part belong together.
- **Bounded context:** the area in which a business term has one precise meaning.

Modules and deployable units are separate decisions. *First find good modules. Then decide which of them need to be deployed separately.*

## 4. TOGAF terminology

| Term | Use here | Label |
|---|---|---|
| Building block | A module or service can be described as one | [TOGAF] |
| Logical Application Component | Function grouped independently of implementation. A bounded context often helps to define it | [TOGAF], link to DDD is [Practice] |
| Physical Application Component | The deployed application or service | [TOGAF] |
| Service orientation | A way of thinking in terms of services and their outcomes | [TOGAF] |
| Microservices Architecture | Covered by a Series Guide (G21I) | [Series Guide] |

Bounded context, hexagonal and clean architecture are *not* TOGAF terms.

## 5. Detailed explanation

### The seven styles

| Style | Idea | Good when | Main cost |
|---|---|---|---|
| **Monolith** | One unit, often without strong inner boundaries | Small product, one team | Hard to change as it grows |
| **Modular monolith** | One unit with enforced modules | A few teams, uncertain boundaries | One shared release and runtime |
| **Microservices** | Small units owned and released separately | Several teams that need independence | Network failures, operations, data consistency |
| **SOA** | Shared, reusable business services with standard contracts | Many existing systems must cooperate | Central dependency, slow agreement |
| **Domain-Driven Design** | Model the business, with one language in each context | Complex business rules | Time with experts |
| **Hexagonal** | Core logic in the centre, with ports and adapters around it | Rules must outlive technology | More types and mapping |
| **Clean** | Dependencies point inward, toward business rules | Same as hexagonal | Too much ceremony in simple applications |

### How each fits the four domains

| Style | Business | Data | Application | Technology |
|---|---|---|---|---|
| **Monolith** | All changes share one release rhythm | One schema, easy transactions | One component supports many capabilities | One runtime, easy to operate |
| **Modular monolith** | A capability maps to a module | Each module owns its tables | Modules are visible building blocks | Same as a monolith |
| **Microservices** | Capability owned by one team | A private store for each service | Many components with contracts | Orchestration, tracing and automation required |
| **SOA** | Business services defined for the enterprise | Agreed message formats | Services reused by several applications | Often a service bus and registry |
| **DDD** | Subdomains show where to invest | Same word, different meaning in each context | Contexts become candidate components | Almost none |
| **Hexagonal** | Rules readable without technology | Storage behind a port | Inside of one component | Technology can be changed at the edge |
| **Clean** | Use cases named after business actions | Entities separate from tables | Inside of one component | Frameworks kept at the edge |

### SOA and microservices

| | SOA | Microservices |
|---|---|---|
| Main aim | Reuse across the enterprise | Independent change |
| Data | Often shared | Private to each service |
| Integration logic | Often in a central bus | In the services |
| Governance | Central | Limits plus team freedom |

Many "failed" SOA programmes failed because of central queues for change, not because services were a bad idea. Microservices can repeat this with a central platform or a shared library.

### DDD in one minute

1. **Subdomains:** *core* (what makes you different), *supporting* and *generic*.
2. **Bounded contexts:** where a language is valid.
3. **Context map:** how contexts relate, for example through an *anti-corruption layer* that translates an old model.

It connects well with Phase B. Capabilities say *what the business does*, and contexts say *where its words change meaning*. They often match, but not always. **[Practice]**

### Hexagonal or clean?

They share the main rule: *business code does not depend on frameworks or databases*. Hexagonal describes inside, outside, ports and adapters. Clean describes rings, with dependencies pointing inward. Choose one vocabulary and do not debate the difference for long.

## 6. Architecture diagrams

### Choosing the number of units

```mermaid
flowchart TB
    A["Find modules by<br/>business meaning"] --> B{"Several teams that must<br/>release separately?"}
    B -->|"No"| C{"Very different scaling,<br/>security or availability?"}
    B -->|"Yes"| D{"Can we operate<br/>many services well?"}
    C -->|"No"| M["Modular monolith"]
    C -->|"Yes, for one part"| D
    D -->|"Not yet"| P["Modular monolith now.<br/>Improve the platform"]
    D -->|"Yes"| S["Separate those parts only"]
```

### Hexagonal structure of Claims

```mermaid
flowchart LR
    REST["REST adapter"] --> UC
    EV["Event consumer"] --> UC
    subgraph CORE["Business core, no Spring or SQL"]
        UC["Check cover<br/>use case"] --> PO["Port:<br/>CoverLookup"]
    end
    AD["Policy API adapter"] -.->|"implements"| PO
    AD --> POL["Policy application"]
```

## 7. Real-world enterprise example

### Meridian uses four of these at once

| Component | Structure | Reason |
|---|---|---|
| **Policy** | Modular monolith, including Quotation | One team, strong transactions between quotation and policy |
| **Claims** | Separate service | Its own team, release rhythm and evidence rules |
| **Product** | Modular monolith | One team. See the [board review](../07-Architecture-Governance/04-worked-board-review.md) |
| **PolicyCore** | Old monolith, shrinking | Replaced part by part |

An early proposal had 23 services, one for almost every database table. The architects tested it with a real request: *add agreed-value cover for classic cars*. It would have changed nine services. With the final boundaries it changes two.

**Testing boundaries with real change requests is worth more than any discussion about the correct size of a service.**

### One word, three meanings

| Context | "Policy" means |
|---|---|
| Policy | The full contract, with versions |
| Claims | Was this person covered for this event on this date? |
| Billing | Something for which money is owed |

A single enterprise-wide `Policy` class would satisfy nobody. Each context keeps a small model, and contracts connect them.

## 8. Java/Spring Boot implementation perspective

The core states what it needs. It does not know that the answer comes over HTTP:

```java
record Cover(LocalDate from, LocalDate to) {
    boolean includes(LocalDate date) {
        return !date.isBefore(from) && !date.isAfter(to);
    }
}

/** Port. Throws CoverUnavailable when no answer can be obtained. */
interface CoverLookup {
    List<Cover> coversFor(String policyNumber);
}

class CoverUnavailable extends RuntimeException {}

final class CheckCover {

    enum Result { COVERED, NOT_COVERED, TRY_LATER }

    private final CoverLookup lookup;

    CheckCover(CoverLookup lookup) {
        this.lookup = lookup;
    }

    Result on(String policyNumber, LocalDate incidentDate) {
        try {
            boolean covered = lookup.coversFor(policyNumber).stream()
                    .anyMatch(cover -> cover.includes(incidentDate));
            return covered ? Result.COVERED : Result.NOT_COVERED;
        } catch (CoverUnavailable e) {
            return Result.TRY_LATER;
        }
    }
}
```

`TRY_LATER` matters. "We could not ask" must never become "you are not covered". Because the core has no framework, this rule can be tested in milliseconds.

**Where to stop:** a simple screen that edits reference data does not need ports, use cases and three models. Use this structure where the rules are valuable.

| Need | Tool |
|---|---|
| Modules inside one application | Spring Modulith |
| Dependency direction | ArchUnit |
| Hard separation at build time | Maven or Gradle modules |

## 9. Azure/cloud implementation perspective

| Structure | Reasonable start |
|---|---|
| One or a few applications | Azure App Service or Azure Container Apps |
| Many services with a platform team | AKS |
| Old application that cannot change yet | Virtual machine, or a container after checks |

A modular monolith is a perfectly good cloud application. Several copies can run in different zones. "Cloud" does not require microservices.

## 10. Architecture decisions and trade-offs

| Decision | You gain | You accept |
|---|---|---|
| Split a service | Independent release | Network failure, no shared transaction |
| Keep one unit | Simple operation and transactions | Shared release and failure |
| Use DDD deeply | Good boundaries in complex areas | Expert time |
| Use hexagonal | Testable, replaceable edges | More mapping |
| Share enterprise services | Less duplication | Queue at the owner |

**ADR-worthy question:** *What evidence would make us split this module?* Write it down before anyone wants to split it.

## 11. Common mistakes

- Starting with microservices before the boundaries are known.
- Making one service per table or per entity.
- Sharing a database between "independent" services.
- Using *domain* as a synonym for *department*.
- Applying clean architecture to simple data entry.
- Calling a structure a monolith as an insult, instead of describing the problem.

## 12. Best practices

- Test boundaries with the last ten real changes.
- Prefer a modular monolith until there is evidence for a split.
- Give every module one owning team.
- Enforce boundaries in the build.
- Put an anti-corruption layer between new models and old ones.
- Describe the need in the Architecture Definition Document, and the style in an ADR.

## 13. Interview questions

1. **When would you choose a modular monolith over microservices?**
   With few teams, uncertain boundaries or strong transactions. It keeps the option to split later, with much less operational work now.
2. **How do DDD and TOGAF fit together?**
   Business capabilities guide where to look. Bounded contexts refine the application and data boundaries in Phase C. TOGAF adds stakeholders, migration and governance, which DDD does not cover.
3. **What is a distributed monolith?**
   Services that must be changed, released or running together. It has the costs of both styles. Signs are a shared schema and coordinated releases.
4. **How would you split a monolith?**
   Find modules, choose one with a clear business benefit, separate its data ownership, route traffic gradually, and remove the old code. Unfinished removal leaves you with two systems.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which statement about TOGAF and architecture styles is correct?
   A) TOGAF requires service-oriented architecture
   B) TOGAF requires microservices
   C) TOGAF can be used with different styles
   D) TOGAF only applies to packaged software
   **Answer: C.**
2. In which phase is the Target Application Architecture mainly developed?
   A) Phase A  B) Phase B  C) Phase C  D) Phase F
   **Answer: C.**
3. **Scenario.** During Phase A, a senior developer insists that the Architecture Vision must state "50 microservices". What should the architect do?
   A) Add the statement, since it is specific
   B) Capture the need behind it, such as independent releases, and assess styles in the later phases
   C) Refuse to discuss technology with developers
   D) Skip to Phase D
   **Best answer: B.** The Vision describes outcomes. The number of services is a result of analysis.

## 15. Practical exercise

1. List the main modules of a system you know, using business words.
2. Take its last ten changes. Count how many modules each one touched.
3. Draw better boundaries, and count again.
4. Choose one word used in several modules, and write its meaning in each.
5. Decide which modules, if any, need separate deployment. Give the evidence.

**Check:** most changes should touch one or two modules. If they do not, separate deployment would make things worse.

## 16. Summary and key takeaways

- Boundaries come first, and deployment second.
- The styles answer different questions and can be combined.
- Independence of teams is the strongest reason for microservices.
- Keep valuable rules free from technology.
- Test a structure with real changes.

## 17. Further reading and official references

- [TOGAF Series Guide: Microservices Architecture (G21I)](https://publications.opengroup.org/guides/togaf/g21i)
- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220)
- [Microservices, James Lewis and Martin Fowler](https://martinfowler.com/articles/microservices.html)
- [Hexagonal Architecture, Alistair Cockburn](https://alistair.cockburn.us/hexagonal-architecture/)
- [The Clean Architecture, Robert C. Martin](https://blog.cleancoder.com/uncle-bob/2012/08/13/the-clean-architecture.html)
- [Spring Modulith](https://spring.io/projects/spring-modulith)
