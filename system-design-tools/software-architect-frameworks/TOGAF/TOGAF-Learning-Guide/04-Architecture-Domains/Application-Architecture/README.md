# Application Architecture

Previous: [Data Architecture](../Data-Architecture/README.md) | [Domains index](../README.md) | Next: [Technology Architecture](../Technology-Architecture/README.md) | Related: [Phase C: Application](../../03-Architecture-Development-Method/Phase-C-Information-Systems/application-architecture.md)

## 1. Topic overview

Application Architecture describes the applications an enterprise uses, what each is responsible for and how they work together. This note covers the portfolio, components, services, interfaces, integration, dependencies, rationalization and modernization. It then designs Meridian's landscape with Spring Boot and an API gateway.

## 2. Why it matters

A single well-designed service cannot rescue a poorly connected landscape. Most enterprise cost and risk sits *between* applications: undocumented interfaces, duplicated functions and dependencies discovered only during failure.

## 3. Key concepts

| Concept | Meaning | Example |
|---|---|---|
| **Component** | A unit with a clear responsibility | Claims |
| **Service** | Behaviour it offers | Register a claim |
| **Interface** | The contract for using it | `POST /claims`, version 1 |
| **Interaction** | One use of an interface | Self-service calls Claims |
| **Dependency** | What fails or changes if another part does | Claims needs policy cover data |

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Application component | An encapsulation of application functionality aligned to implementation structure | [TOGAF] |
| Application service | A discrete behaviour offered by an application component | [TOGAF] |
| Application Portfolio catalog | A maintained list of the enterprise's applications | [TOGAF] |
| Interface catalog | A record of the interfaces between applications | [TOGAF] |
| Application rationalization | Reducing and simplifying the portfolio | [Practice] |

## 5. Detailed explanation

### Portfolio and rationalization

Record a few facts, and keep them accurate: owner, capability, users, cost, technology, support end date and data sensitivity.

A common way to classify is TIME **[Practice]**:

| | Low technical fit | High technical fit |
|---|---|---|
| **High business value** | **Migrate** | **Invest** |
| **Low business value** | **Eliminate** | **Tolerate** |

Rationalization often fails at the last step. Savings arrive only when the old application is really switched off, with its data archived and contract ended.

### Dependency mapping

Combine several sources, because each one misses something:

| Source | Finds | Misses |
|---|---|---|
| Interviews and documents | Intention | What people forgot |
| Code and configuration | Declared clients | Unused or external callers |
| Distributed traces | Real calls | Rare or uninstrumented calls |
| Database audit logs | Hidden sharing | Applications using one shared account |
| Network flow logs | All connections | Business meaning |

Observe for at least one full business cycle. Yearly jobs do not appear in a one-week sample.

### Integration styles

| Style | Good for | Main risk |
|---|---|---|
| Synchronous API | Questions that need an immediate answer | Failures spread along the chain |
| Asynchronous events | Announcing facts to many consumers | Harder to follow and test |
| Commands on a queue | Work that must be done once by one receiver | Growing backlog |
| Files | Large volumes, external partners | Late discovery of errors |
| Shared database | Nothing new | Hidden coupling |

### API architecture

| Layer | Purpose |
|---|---|
| **Gateway** | Authentication, rate limits, routing, visibility |
| **Experience API** (optional) | Shapes data for one channel |
| **Domain API** | Stable business operations owned by one team |

Treat an API as a product: it has users, an owner, a version policy and an end date. Do not add layers simply to complete a diagram.

### Choosing an application style

| Style | Good default when | Warning sign |
|---|---|---|
| **Monolith** | One team, new product | Several teams block one another |
| **Modular monolith** | Several modules, shared release | Modules bypass each other's interfaces |
| **Microservices** | Independent teams, different scaling | Services always change together |
| **Package or SaaS** | Commodity capability | Heavy customization |

### Modernization

Options range from *rehost* to *replace*, described in [Phase E](../../03-Architecture-Development-Method/Phase-E-Opportunities-Solutions/README.md). Choose for each application by asking what prevents it from supporting the business.

## 6. Architecture diagrams

### Dependency view: what fails together?

```mermaid
flowchart LR
    SS["Self-service"] ==> GW["API gateway"]
    GW ==> CL["Claims"]
    CL -.->|"local copy"| CU["Customer"]
    CL ==>|"cover check"| PO["Policy"]
    PO ==> PC["PolicyCore"]
    PC ==> OR[("Oracle")]
```

Thick lines are needed for the request to succeed. Dotted lines are not. This drawing shows that registering a claim depends on Oracle, which the box diagram in Phase C did not make obvious.

### Registering a claim, redesigned

```mermaid
sequenceDiagram
    participant S as Self-service
    participant C as Claims
    participant E as Event stream
    participant P as Policy
    S->>C: Register claim
    C->>C: Save as RECEIVED
    C-->>S: Accepted, with reference
    C->>E: ClaimRegistered
    E->>P: ClaimRegistered
    P->>E: CoverConfirmed or CoverNotFound
    E->>C: Result
    C->>C: Move to OPEN or REVIEW
```

A customer can now report an accident even if PolicyCore is down. The business agreed to this change of process: a claim is *received* first and *checked* afterwards.

## 7. Real-world enterprise example

### Meridian's target landscape

| Component | Type | Owns | Offers |
|---|---|---|---|
| **API gateway** | Managed product | No business data | Entry for all channels |
| **Customer** | Spring Boot service | Customer | Query, update, customer events |
| **Product** | Spring Boot service | Product rules | Query, publish, product events |
| **Policy** | Spring Boot modular application | Quote, Policy | Quote, issue, renew, policy events |
| **Claims** | Spring Boot service | Claim | Register, assess, claim events |
| **Billing adapter** | Small Spring Boot service | Exchange status only | Translates events for BillingHub |
| **PolicyCore** | Legacy, shrinking | Policies not yet moved | Accessed only through Policy |

Seven parts, not seventy. The aim was independence where it had value.

### Two decisions worth studying

**No separate notification service at first.** The team wanted one because "every architecture has it". Only Claims sent messages, so they used a library in Claims and recorded the condition for separation: a third sender, or a shared customer preference rule.

**The gateway contains no business rules.** A proposal to calculate broker discounts there was refused. The rule belongs in Policy. In the gateway it would be hidden, hard to test, and absent from calls that do not pass through.

### Rationalization result

| Application | TIME result | Action |
|---|---|---|
| PolicyCore | Migrate | Move step by step to Policy |
| Northway Motor | Eliminate, after migration | WP6 and WP7 |
| BillingHub | Tolerate | Keep, isolate with the adapter |
| BrokerPortal | Invest | Move to published APIs |
| CustomerWeb | Migrate | Replace with self-service |

## 8. Java/Spring Boot implementation perspective

### A contract that belongs to the business, not the database

```java
@RestController
@RequestMapping("/v1/claims")
class ClaimController {

    private final ClaimRegistration registration;

    ClaimController(ClaimRegistration registration) {
        this.registration = registration;
    }

    @PostMapping
    ResponseEntity<ClaimReceipt> register(
            @RequestHeader("Idempotency-Key") UUID requestId,
            @RequestBody NewClaim claim) {
        ClaimReceipt receipt = registration.register(requestId, claim);
        return ResponseEntity.accepted()
                .location(URI.create("/v1/claims/" + receipt.reference()))
                .body(receipt);
    }
}

record NewClaim(String policyNumber, LocalDate incidentDate, String description) {}

record ClaimReceipt(String reference, String status) {}

interface ClaimRegistration {
    /** Repeating a request ID returns the original receipt. */
    ClaimReceipt register(UUID requestId, NewClaim claim);
}
```

Points to notice:

- **Separate types** keep database changes out of the API.
- **`202 Accepted`** honestly says that the work has not finished.
- **`Idempotency-Key`** prevents a repeated tap on a poor connection from creating two claims.
- The example leaves out input validation and authorization, and a real endpoint needs both.

### Calling another service

Every remote call needs a timeout. Add retries only when repeating is safe, with increasing delays and a limit. A circuit breaker helps when failing quickly is better than waiting. Without limits, one slow service can use up the threads of all its callers.

### Virtual threads

Virtual threads (Java 21 and later) make blocking calls cheaper to wait for. They do not make the other system faster, and they remove an accidental limit: thousands of requests can now reach a small database pool. Set limits on purpose.

## 9. Azure/cloud implementation perspective

| Need | Candidate | Note |
|---|---|---|
| API gateway | API Management | Keep policies in source control |
| Service hosting | AKS, Container Apps or App Service | Choose by control needed and skills |
| Facts to many consumers | Event Hubs | Consumers read a log at their own pace |
| Work for one receiver | Service Bus | Queues, sessions, dead-letter handling |
| Reaction to Azure resource events | Event Grid | Lightweight notifications |
| Tracing | Application Insights with OpenTelemetry | Use one trace identifier across all components |

Event Hubs and Service Bus solve different problems. A log suits facts that many can read again. A queue suits tasks that someone must complete.

## 10. Architecture decisions and trade-offs

| Decision | Benefit | Cost |
|---|---|---|
| One shared gateway | Consistent control | A shared dependency, and possible queue for changes |
| Orchestration (one coordinator) | Visible flow | The coordinator knows a great deal |
| Choreography (services react) | Loose coupling | The full flow is hard to see |
| API per channel | Fits each user interface | More to maintain |
| Synchronous cover check | Simple, immediate | Claims stop when Policy stops |

## 11. Common mistakes

- Drawing all arrows the same way, which hides what is critical.
- Creating services from entities, so each operation crosses several of them.
- Putting business logic in the gateway or in integration flows.
- Retrying without limits during an outage.
- Versioning APIs but never retiring old versions.
- Counting modernization as finished while the old application still runs.

## 12. Best practices

- Maintain the portfolio from automated data where you can.
- Keep synchronous chains short.
- Assign one owning team to each component.
- Publish contracts, and test compatibility in the build.
- Write the condition that would justify a further split.
- Celebrate retirements as much as launches.

## 13. Interview questions

1. **How do you find undocumented dependencies?**
   Combine traces, network logs, database audit data, code and interviews, over a full business cycle. Then restrict access in a controlled way and see what fails.
2. **Orchestration or choreography?**
   Use orchestration for long or regulated flows that need visible status and compensation. Use choreography for simple reactions by independent consumers. Many landscapes need both.
3. **What belongs in an API gateway?**
   Concerns common to all traffic: authentication, limits, routing and monitoring. Business rules and detailed authorization stay in the services, which must not assume that all calls pass through the gateway.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which artifact is a maintained list of the applications in the enterprise?
   A) Interface catalog
   B) Application Portfolio catalog
   C) Principles catalog
   D) Technology Standards catalog
   **Answer: B.**
2. Which diagram shows the communication paths between applications?
   A) Application Communication diagram
   B) Value Stream Map
   C) Data Lifecycle diagram
   D) Organization Map
   **Answer: A.**
3. **Scenario.** The target proposes 60 microservices for two development teams. The stated reason is flexibility. What is the best advice?
   A) Approve, as microservices are modern practice
   B) Reassess the number of deployable units against team structure, quality requirements and operating ability
   C) Reject microservices permanently
   D) Hire enough people to operate 60 services
   **Best answer: B.** Logical components can remain separate modules without all being deployed separately.

## 15. Practical exercise

1. Draw the dependencies of one important user action, with critical links in thick lines.
2. Find the weakest system on that path.
3. Redesign the flow so that the action succeeds without it. What must the business accept?
4. Classify five applications with TIME.
5. Write an API contract for one operation, including behaviour when the request is repeated.

**Check:** discuss step 3 with someone from the business. The best technical design fails if the process change is unacceptable.

## 16. Summary and key takeaways

- Look first at what happens *between* applications.
- Distinguish critical dependencies from optional ones.
- Separate deployment only where independence has value.
- Changing the business process can remove a technical dependency.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*
- [Microservices Architecture (G21I)](https://publications.opengroup.org/guides/togaf/g21i)
- [Application Portfolio Consolidation (G18B)](https://publications.opengroup.org/guides/togaf/g18b)
- [Azure: choose between messaging services](https://learn.microsoft.com/azure/service-bus-messaging/compare-messaging-services)
- [Enterprise Integration Patterns](https://www.enterpriseintegrationpatterns.com/)
