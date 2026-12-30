# Phase C: Application Architecture

Previous: [Data Architecture](data-architecture.md) | [Phase C index](README.md) | Next: [Phase D: Technology Architecture](../Phase-D-Technology-Architecture/README.md)

## 1. Topic overview

This part of Phase C defines the applications needed, what each is responsible for, and how they interact. It works at the level of the *portfolio*, not the internal design of one system.

## 2. Why it matters

This is the most familiar phase for a Java architect, which makes it risky. It is tempting to jump into service design. The enterprise questions come first: which applications should exist, which duplicate each other, and which should be retired?

## 3. Key concepts

- **Application component:** a unit of application functionality with a clear responsibility.
- **Application service:** behaviour a component offers to others.
- **Portfolio:** the full set of applications, viewed as investments.
- **Rationalization:** reducing overlap by keeping, changing, merging or retiring applications.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Application Architecture | A blueprint for the applications to be deployed, their interactions and their relationship to core business processes | [TOGAF] |
| Logical application component | Application functionality described independently of any product | [TOGAF] |
| Physical application component | An actual application, product or deployable unit | [TOGAF] |
| Architecture Building Block (ABB) | A required capability that shapes the choice of solution | [TOGAF] |
| Strangler fig, bounded context | Modernization and design terms | [Practice] |

## 5. Detailed explanation

### Objective

Develop a Target Application Architecture that supports the Business Architecture and the vision, and identify roadmap components from the gaps.

### Activities

Within the nine-step pattern, the application-specific work is to:

1. list the applications, their owners, costs and lifecycle status
2. map applications to capabilities
3. find overlaps and missing support
4. define the target logical components
5. define their interactions
6. decide what happens to each current application

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Capabilities, value streams and gaps from Phase B | Application sections of the draft Architecture Definition Document |
| Entity ownership from Data Architecture | Application sections of the draft Architecture Requirements Specification |
| Existing application inventory | Application components of the Architecture Roadmap |
| Application principles and standards | |

### Key stakeholders

| Stakeholder | Concern |
|---|---|
| Application owners | The future of their system |
| Business users | Continuity and usability |
| Delivery teams | Clear boundaries |
| Finance | Licence and support cost |
| Vendors | Contracts and product direction |
| Operations | Ability to support it |

### Artifacts

| Type | Examples |
|---|---|
| **Catalogs** | Application Portfolio, Interface |
| **Matrices** | Application/Function, Application/Organization, Role/Application, Application Interaction |
| **Diagrams** | Application Communication, Application Use-Case, Process/Application Realization, Application Migration, Software Engineering |

### Decisions made

- The fate of each application
- Responsibilities of each target component
- Buy, build or reuse
- Integration styles

### Questions to ask

1. Which capability would stop if we turned this application off?
2. Which applications do the same job, and why were both kept?
3. Which interfaces are missing from the documentation?
4. Would a well-structured monolith be enough?
5. Who will own this component in three years?

## 6. Architecture diagrams

### Target application communication

```mermaid
flowchart TB
    CW["Self-service"] --> GW["API gateway"]
    BP["Broker portal"] --> GW
    GW --> PR["Product"]
    GW --> CU["Customer"]
    GW --> PO["Policy"]
    GW --> CL["Claims"]
    PR -.->|events| ES["Event stream"]
    CU -.->|events| ES
    PO -.->|events| ES
    CL -.->|events| ES
    ES -.-> BA["Billing adapter"]
    BA --> BH["BillingHub"]
    ES -.-> RP["Reporting"]
```

Solid lines are requests, and dotted lines are events. The boxes are logical components. This diagram does not say that each one is a microservice.

## 7. Real-world enterprise example

### Capability support at Meridian

| Capability | Supported by | Finding |
|---|---|---|
| Product Configuration | PolicyCore code, Northway code | No real application support |
| Customer Information | Four applications | No authority |
| Policy Administration | PolicyCore, Northway Motor | Duplicated |
| Claims Assessment | ClaimsDesk, Northway Motor | Duplicated |
| Premium Collection | BillingHub | Adequate |

### Decisions for each application

| Application | Decision | Reason |
|---|---|---|
| PolicyCore | **Reduce step by step** | Valuable rules, but too large to replace at once |
| ClaimsDesk | **Refactor** | Sound function, wrong data access |
| Northway Motor | **Migrate, then retire** | Duplicate, once agreed-value cover is supported |
| BillingHub | **Keep**, add an adapter | A commodity, and out of scope |
| BrokerPortal | **Keep**, change its interface | Recent technology |
| CustomerWeb | **Replace** | Cannot meet goal G2 |
| ReportMart | **Move to a new source** | Depends on the shared database |

Only one of seven applications is replaced outright. Teams often expect a modernization to rebuild everything.

### Service or module?

The team did not want to assume microservices:

| Component | Changes often? | Different scaling? | Separate team? | Choice |
|---|---|---|---|---|
| Product | Yes | No | Yes | Separate service |
| Customer | Moderately | Yes, self-service traffic | Yes | Separate service |
| Quotation and Policy | Together | Similar | Same team | Two modules in one application |

## 8. Java/Spring Boot implementation perspective

### Protecting a new service from the old model

An **anti-corruption layer** translates between the old and new models, so PolicyCore's codes do not spread.

```java
/** What the claims domain needs to know, in its own terms. */
interface PolicyLookup {
    Optional<CoverSummary> findCover(String policyNumber, LocalDate incidentDate);
}

record CoverSummary(String policyNumber, CoverStatus status) {}

enum CoverStatus { IN_FORCE, NOT_IN_FORCE }

/** Row as PolicyCore stores it. */
record PolicyCoreRow(String polNo, String statCd, LocalDate effDt, LocalDate expDt) {}

/** The only class that understands PolicyCore's codes and dates. */
final class PolicyCoreTranslator {

    CoverSummary toCover(PolicyCoreRow row, LocalDate incidentDate) {
        boolean active = switch (row.statCd()) {
            case "A", "R" -> true;   // active, renewed
            case "C", "L" -> false;  // cancelled, lapsed
            default -> throw new IllegalStateException(
                    "Unknown PolicyCore status: " + row.statCd());
        };
        // PolicyCore's expiry date is the first day without cover.
        boolean inPeriod = !incidentDate.isBefore(row.effDt())
                && incidentDate.isBefore(row.expDt());
        return new CoverSummary(row.polNo(),
                active && inPeriod ? CoverStatus.IN_FORCE : CoverStatus.NOT_IN_FORCE);
    }
}
```

An unknown code fails clearly. Quietly treating it as "not covered" could reject a valid claim.

This simplified example ignores cancellation dates: a policy cancelled today may still have covered an incident last month. A real translator must handle that.

### Replacing PolicyCore gradually

The **strangler fig** approach sends one capability at a time to the new component through a routing layer, while the rest stays on PolicyCore. It works only if the *old code path and data access are finally removed*. Otherwise you pay for two systems.

## 9. Azure/cloud implementation perspective

| Architecture need | Possible Azure building block |
|---|---|
| API gateway | Azure API Management |
| Containerized services | AKS or Azure Container Apps |
| Simple web applications | App Service |
| Event stream | Event Hubs |
| Queues and business messaging | Service Bus |
| Workflow between SaaS products | Logic Apps |

Keep the *need* and the *product* in separate columns, as here. The need is an ABB, and the product is a candidate SBB.

## 10. Architecture decisions and trade-offs

| Decision | Favour the first when | Favour the second when |
|---|---|---|
| Modular monolith or microservices | One or two teams, shared release rhythm | Separate teams, different scaling or release needs |
| Requests or events | The caller needs an answer now | Others only need to know that something happened |
| Buy or build | The capability is a commodity | It differentiates you |
| Gradual replacement or full rewrite | The system is large and critical | It is small and well understood |

Microservices exchange complexity in code for complexity in operations. That is worthwhile only when independence brings real value.

## 11. Common mistakes

- Creating one microservice per entity or per capability without further thought.
- Building a "distributed monolith": services that must be released together.
- Listing applications without owners or costs.
- Having no retirement plan, so the portfolio only grows.
- Putting business rules in the API gateway.
- Copying the existing application structure into the target.

## 12. Best practices

- Give every application a decision and a date for its next review.
- Define a component by its responsibility and by what it does *not* do.
- Confirm interfaces from network and log data.
- Record important choices as ADRs.
- Plan the removal of old components as real, funded work.

## 13. Interview questions

1. **How do you decide whether to split a monolith?**
   Find what the monolith is preventing: independent releases, scaling or team ownership. Try stronger modules first if those would solve it. Extract the part with the clearest benefit and boundary.
2. **How do you rationalize a portfolio of 200 applications?**
   Map them to capabilities, compare business value, technical health and cost, group duplicates, then decide on keep, invest, migrate or retire. Start where overlap and cost are high and dependencies are few.
3. **How do you prevent a distributed monolith?**
   Give each service its own data, compatible interfaces and independent tests and pipeline. Watch how often services are released together, because that reveals coupling.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. The Application Architecture is mainly concerned with:
   A) The internal class design of each system
   B) The major applications, their interactions and their relationship to business processes
   C) Server and network configuration
   D) Project schedules
   **Answer: B.**
2. A product-independent description such as "event streaming capability" is best described as:
   A) A Solution Building Block
   B) An Architecture Building Block
   C) An Architecture Contract
   D) A Transition Architecture
   **Answer: B.**
3. **Scenario.** The target removes an application that one department says is essential. The department was missing from the stakeholder map. What is the best action?
   A) Proceed, because the target is approved
   B) Add the department as a stakeholder, understand the need, and reassess the gap analysis and target
   C) Keep the application permanently
   D) Ask the department to raise the issue in Phase H
   **Best answer: B.** An application missing from the target may be an intentional removal or an oversight. Gap analysis exists to tell them apart.

## 15. Practical exercise

1. Build a portfolio table for 10 applications: owner, capability, cost, technical health.
2. Mark duplicates.
3. Give each application a decision: keep, change, replace or retire.
4. Draw the target interactions, separating requests from events.
5. For one component, decide between service and module, using the four-column table above.

**Check:** if you retired nothing, look again. If you replaced everything, look again too.

## 16. Summary and key takeaways

- Decide which applications should exist before designing them.
- Map applications to capabilities to expose overlap.
- Logical components are not automatically microservices.
- Modernization is finished only when the old parts are removed.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Phase C
- [TOGAF Series Guide: Microservices Architecture (G21I)](https://publications.opengroup.org/guides/togaf/g21i)
- [TOGAF Series Guide: An Approach to Selecting Building Blocks (G248)](https://publications.opengroup.org/guides/togaf/g248)
- [Strangler Fig, Martin Fowler](https://martinfowler.com/bliki/StranglerFigApplication.html)
