# What Enterprise Architecture Is and Why It Exists

[Module index](README.md) | Next: [Architecture scopes and roles](02-architecture-scopes-and-roles.md)

## 1. Topic overview

Enterprise Architecture (EA) describes how an organization's business, data, applications and technology fit together, and guides how they should change to meet its goals. This note covers its purpose, its value, and how it links business strategy to IT strategy.

## 2. Why it matters

Individual projects optimize for themselves. Each decision can be sensible while the total becomes slow, duplicated and costly. EA is the discipline that looks at the total.

For you, it changes the question. "What is the best design for this system?" becomes "Should this system exist, and what must it have in common with the others?"

## 3. Key concepts

- **Enterprise:** the organization, or group of organizations, being considered. It may be a whole company, a division, or a chain of partners.
- **Baseline and target:** the architecture today, and the architecture you intend to reach.
- **Gap:** the difference between them, which becomes the work.
- **Alignment:** being able to trace a technology investment to a business goal.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Enterprise | Any collection of organizations with common goals | [TOGAF] |
| Architecture | The fundamental concepts or properties of a system in its environment, including its elements, relationships, and principles of design and evolution. TOGAF draws on ISO/IEC/IEEE 42010 here | [TOGAF] |
| Architecture domain | One of the four areas: Business, Data, Application, Technology | [TOGAF] |
| Baseline / Target Architecture | The defined starting state / the defined future state | [TOGAF] |
| Transition Architecture | A formally described intermediate state | [TOGAF] |

## 5. Detailed explanation

### What EA produces

The useful output of EA is **better decisions**. Models and documents matter only when they support one, such as:

- which systems to invest in, replace or retire
- which data has a single owner
- which technologies are standard, and when an exception is justified
- in what order to change things so that each step is safe and useful

### Why organizations need it

| Pressure | Without EA | What EA adds |
|---|---|---|
| Growth and acquisition | Duplicate systems remain for years | A view of overlap and a consolidation plan |
| Regulation | Each team interprets the rule alone | One traceable response across systems |
| Speed | Hidden coupling slows every change | Clear boundaries and shared platforms |
| Cost | Spending is visible per project only | Spending is visible per capability |
| Technology risk | Unsupported software found during an incident | Lifecycle planning |

### Linking business strategy to IT strategy

The most reliable link is the **business capability**: something the business must be able to do, regardless of who does it or with what system. Strategy says which capabilities must improve. Architecture says what must change to improve them.

The link runs both ways. Technology can also open a strategic option, such as event data making usage-based motor insurance possible.

### When EA is not worth much

EA costs time. A small company with one product and one team rarely needs a formal function. EA also fails where it has no influence on funding or delivery, because it then only describes decisions made elsewhere. **[Practice]**

## 6. Architecture diagrams

```mermaid
flowchart TB
    S["Business strategy<br/>G1: launch products faster"] --> C["Capability to improve<br/>Product Configuration"]
    C --> B["Business: product team can change rules"]
    C --> D["Data: product definitions have one owner"]
    C --> A["Application: product rules separated from PolicyCore"]
    C --> T["Technology: automated, frequent deployment"]
    B --> R["Roadmap"]
    D --> R
    A --> R
    T --> R
    R -->|"measured result"| S
```

Remove any one branch and the goal is at risk. Automated deployment does not help if product rules still need a developer.

## 7. Real-world enterprise example

[Meridian](00-meridian-landscape.md) had three proposals competing for one budget:

1. Rewrite PolicyCore as microservices.
2. Rebuild CustomerWeb with a modern front end.
3. Upgrade Northway's SQL Server.

Each had a reasonable case. Tested against the goals, the picture changed. The front end could not deliver G2 without a shared customer record. Upgrading Northway extended the life of a duplicate system. The rewrite supported G1, but only the product configuration part.

The resulting plan was a customer data foundation, then extraction of product configuration, then a decision on migrating Northway. None of the original proposals survived unchanged. That is what EA contributes.

## 8. Java/Spring Boot implementation perspective

Your codebase already contains enterprise facts. Look for:

- **Shared schemas.** Several applications with JPA entities on the same table indicate missing data ownership.
- **Copied DTOs and client code.** Repeated `Customer` classes with different fields indicate there is no agreed definition.
- **Runtime versions.** Java and Spring Boot versions across repositories form the start of a technology lifecycle register.
- **Outbound clients.** `RestClient`, `WebClient`, Feign and JDBC configuration reveal the real dependency map, which often differs from the documented one.

One low-cost start is to have each service's build publish its name, owner, runtime version and dependencies to a catalogue. It stays current because the build maintains it.

## 9. Azure/cloud implementation perspective

Cloud makes it easier to create systems, so it increases the need for enterprise-level decisions. In Azure, these appear as:

- management groups and subscriptions that reflect ownership
- Azure Policy that enforces agreed standards
- resource tags that connect cost to a capability or owner

A tag such as `capability=claims` lets you report cloud spending in business terms.

## 10. Architecture decisions and trade-offs

| Decision | Option A | Option B | Consider |
|---|---|---|---|
| Scope of first effort | Whole enterprise, shallow | One segment, deep | A segment shows value sooner. A shallow map reveals overlap |
| Baseline detail | Document thoroughly | Document only what decisions need | Detail goes stale quickly. Prefer the second |
| Standardize or allow variety | Lower cost, easier staffing | Better local fit | Standardize what does not differentiate the business |

## 11. Common mistakes

- Documenting the whole current state before making any decision.
- Treating EA as a larger form of solution design.
- Starting from a technology ("we need Kafka") and looking for a goal to justify it.
- Measuring success by the number of models produced.
- Calling IT "aligned" because it delivers what was requested. Alignment includes challenging the request.

## 12. Best practices

- Begin with a decision someone needs to make, and a date.
- Trace every initiative to a goal. If you cannot, question the initiative.
- Name an owner for each application and each major data entity.
- Use business language with business stakeholders.
- Keep models at the lowest level of detail that supports the decision.

## 13. Interview questions

1. **How would you explain EA to a CFO?**
   It shows what we spend on each business capability, where we pay twice, and which investments must come first. It reduces the chance of funding projects that block each other.
2. **How do you show the value of EA?**
   Through outcomes that can be traced to architecture decisions: systems retired, duplicate spending avoided, shorter lead time, risks closed. Be honest that attribution is shared with delivery teams.
3. **What would you do in your first 90 days?**
   Learn the goals, map the main capabilities to applications, find one costly decision that is pending, and help make it well.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which are the four architecture domains commonly accepted as subsets of an overall Enterprise Architecture in TOGAF?
   A) Business, Data, Application, Technology
   B) Business, Security, Application, Network
   C) Strategy, Process, Software, Infrastructure
   D) Data, Integration, Application, Cloud
   **Answer: A.** Security is handled as a concern across the domains, not as a fifth one.
2. In TOGAF, an "enterprise" can be:
   A) Only a complete legal company
   B) Only the IT department
   C) Any collection of organizations with common goals
   D) Only a commercial business
   **Answer: C.** It may also include partners and suppliers.

## 15. Practical exercise

Choose one recent project from your own experience.

1. Write the business goal it supported in one sentence.
2. Name the capability it improved.
3. List what changed in each of the four domains.
4. Identify another system that already did part of the same job.

**Check:** if step 1 took more than a few minutes, you have found an alignment problem worth discussing.

## 16. Summary and key takeaways

- EA manages the whole; projects optimize the parts.
- Its product is better decisions, not documents.
- Capabilities connect strategy to systems.
- The four domains must change together for a goal to be met.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Introduction and Core Concepts*
- [TOGAF Series Guide: Business Capabilities, Version 2 (G211)](https://publications.opengroup.org/guides/togaf/g211)
- Ross, Weill and Robertson, *Enterprise Architecture as Strategy* (Harvard Business School Press, 2006)
