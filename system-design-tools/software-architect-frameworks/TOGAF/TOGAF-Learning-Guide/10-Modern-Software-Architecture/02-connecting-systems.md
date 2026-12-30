# Connecting Systems

Previous: [Structuring applications](01-structuring-applications.md) | [Module index](README.md) | Next: [Platforms and security](03-platforms-and-security.md)

## 1. Topic overview

This note covers how systems work together: **enterprise integration architecture**, **API-led connectivity**, **event-driven architecture**, and the realities of **distributed systems** that affect them all.

## 2. Why it matters

In most enterprises, the connections are older, less documented and more fragile than the applications. They also cross team boundaries, so nobody feels fully responsible. This is where an enterprise architect often adds the most value.

## 3. Key concepts

| Interaction | Meaning | Ask |
|---|---|---|
| **Query** | Give me information now | Can I use a copy if you are not available? |
| **Command** | Please do this | How do I know whether it was done? |
| **Event** | This has happened | Who needs to know, now or in the future? |

- **Synchronous:** the caller waits.
- **Asynchronous:** the caller continues.
- **Contract:** what both sides rely on.
- **Partial failure:** one part has failed while others continue.

An event name is in the past tense: `ClaimRegistered`. "SendEmailEvent" is a command wearing the wrong clothes.

## 4. TOGAF terminology

| Term | Use here | Label |
|---|---|---|
| Interoperability | The ability to share information and services | [TOGAF] |
| Application Communication diagram | Shows how applications communicate | [TOGAF] |
| Application Interaction matrix | Which application communicates with which | [TOGAF] |
| Interface catalog | List of interfaces between applications | [TOGAF] |
| Integration Information Infrastructure Reference Model (III-RM) | Older TOGAF reference model about information flow, now historical | [TOGAF], historical |

*API-led connectivity* is an industry term made popular by MuleSoft. *Event-driven* and *saga* are general industry terms.

## 5. Detailed explanation

### The four approaches

| Approach | Idea | Good when | Main cost |
|---|---|---|---|
| **Enterprise integration** | A planned way to connect many different systems | Packages, partners and old systems | Can become a central bottleneck |
| **API-led** | Capabilities offered as managed APIs, often in layers | Many consumers and channels | Extra calls, too many layers |
| **Event-driven** | Publish facts, and let others react | Several consumers, work that can wait | Harder to follow, delayed consistency |
| **Distributed systems thinking** | Expect delay, failure and duplicates | Always, once there is a network | Design and test effort |

### How each fits the four domains

| Approach | Business | Data | Application | Technology |
|---|---|---|---|---|
| **Enterprise integration** | Shows processes that cross systems and partners | Mapping between formats | Integration components and an interface catalogue | Broker, file transfer, gateway |
| **API-led** | Capabilities can be offered to partners | Data shared only by contract | System, process and experience APIs | API gateway, developer portal |
| **Event-driven** | Processes react and continue without waiting | Events are facts, consumers keep copies | Producers do not know consumers | Durable event platform |
| **Distributed systems** | Business must say what delay is acceptable | Consistency chosen for each case | Timeouts, retries, idempotency | Zones, networks, clocks |

### API-led layers

| Layer | Purpose | Example |
|---|---|---|
| **System** | Hide an old or external system | Access to PolicyCore |
| **Process** | Combine steps | Register a claim |
| **Experience** | Suit one channel | Mobile claim summary |

These are roles, not a requirement. A call that passes through three layers with no added value has three more places to fail.

### Event-driven choices

| Style | Content | Trade-off |
|---|---|---|
| **Notification** | "Claim C-81 changed" | Small, but consumers must call back |
| **State transfer** | Event includes the useful data | Consumers are independent, but data is copied |
| **Event sourcing** | Events *are* the record | Full history, but a large design commitment |

Event sourcing is *not* needed for event-driven integration.

**Choreography or orchestration?** With choreography, each service reacts to events. With orchestration, one component directs the steps. Use orchestration when somebody will ask, "Where is my case now?"

### What a network changes

1. **No answer is not a "no".** The work may have been done.
2. **Messages may arrive twice, late or in a different order.**
3. **Clocks differ** between machines.
4. **Retries can cause an outage.** If three layers each try three times, one request can become 27 calls to the last service.
5. **There is no shared transaction.** Use an outbox, idempotent consumers and compensation.

**CAP in plain words:** when the network separates copies of data, you must choose between refusing some requests and possibly giving an answer that is not current. This is a business question: *which is worse here?*

## 6. Architecture diagrams

### Choosing the interaction

```mermaid
flowchart TB
    Q{"Does the caller need<br/>the answer to continue?"} -->|"No"| E{"Is it a fact that<br/>others may use?"}
    Q -->|"Yes"| C{"Would a recent<br/>copy be good enough?"}
    E -->|"Yes"| EV["Publish an event"]
    E -->|"No, one receiver must act"| QU["Send a command<br/>through a queue"]
    C -->|"Yes"| LC["Keep a local copy,<br/>updated by events"]
    C -->|"No"| API["Synchronous API<br/>with a timeout"]
```

### A payment when the answer is lost

This shows a general pattern, not one of Meridian's interfaces. It assumes a payment provider that can be asked for the status of a payment.

```mermaid
sequenceDiagram
    participant C as Claims
    participant B as Payment adapter
    participant H as Payment provider
    C->>C: Claim approved, saved with outbox entry
    C-)B: PaymentRequested (payment ID)
    B->>H: Pay, using the payment ID
    H--xB: No answer
    B->>H: What is the status of this payment ID?
    H-->>B: Completed
    B-)C: PaymentCompleted
    C->>C: Claim marked as paid
```

After the timeout, the adapter *asks* before it tries again. Paying twice is worse than paying a minute later.

## 7. Real-world enterprise example

### From 31 connections to a managed set

Meridian's first interface catalogue took five weeks. It listed 31 connections, including 11 direct database reads and four nightly files. Two had no known owner.

| Finding | Decision |
|---|---|
| Six systems read customer tables | Customer API and change events |
| ReportMart read everything at night | Events to the data platform |
| Brokers received a CSV file by email | Partner API, with secure file transfer for small brokers |
| BillingHub exchanges only nightly files | Billing adapter collects events and creates the files |
| One file had no reader | Switched off after a 30-day test |

### Not everything became an event

| Need | Choice | Reason |
|---|---|---|
| Is the customer covered? | API call, tried again later if necessary | Must be current. The claim is accepted first (ADR-018) |
| Product versions in quotation | Local copy | Quotes must work when Product is down (ADR-021) |
| Claim registered | Event | Four consumers now, others later |
| Yearly regulator report | Secure file | The regulator defines it |

A fashionable single answer, such as "everything through Kafka", would have failed at least two of these.

## 8. Java/Spring Boot implementation perspective

When services call each other, each must respect the time the caller has left. Otherwise work continues after everyone has stopped waiting:

```java
/** The moment by which the whole request must finish. */
record Deadline(Instant end) {

    /** Time allowed for the next call: its own limit, or less if time is short. */
    Duration limitFor(Duration callLimit, Instant now) {
        Duration left = Duration.between(now, end);
        if (left.isNegative() || left.isZero()) {
            throw new DeadlineExceeded();
        }
        return left.compareTo(callLimit) < 0 ? left : callLimit;
    }
}

class DeadlineExceeded extends RuntimeException {}
```

| Concern | Spring option |
|---|---|
| Calls with timeouts | `RestClient` with a configured request factory |
| Retry and circuit breaker | Resilience4j |
| Publish reliably | Outbox table, or Spring Modulith event publication |
| Consume safely | Idempotent consumer, dead-letter topic |
| Contract tests | Spring Cloud Contract, or Pact |
| Protocol translation | Spring Integration, or Apache Camel |

Retry in **one** layer, with a growing and slightly random delay, and only when repetition is safe.

## 9. Azure/cloud implementation perspective

| Need | Azure service |
|---|---|
| Publish and control APIs | API Management |
| Commands and queues, ordered sessions, dead-lettering | Service Bus |
| High-volume event streams, Kafka clients | Event Hubs |
| Reaction to resource and application events | Event Grid |
| Connect packages with little code | Logic Apps |

Microsoft documents the differences between its messaging services. Choose by *need*, since a queue for commands and a stream for facts behave differently. See [Azure messaging comparison](https://learn.microsoft.com/azure/service-bus-messaging/compare-messaging-services).

## 10. Architecture decisions and trade-offs

| Decision | You gain | You accept |
|---|---|---|
| Synchronous call | Simple, immediate answer | Shared failure |
| Event | Independence, new consumers | Delay, harder tracing |
| Local copy | Works when the owner is down | Old data for a time |
| Orchestration | Visible progress | A central component |
| Choreography | No central component | Process hidden in many places |
| Central integration team | Consistency | A queue for every change |

## 11. Common mistakes

- Replacing point-to-point calls with point-to-point topics.
- Publishing database rows as events, so that everyone depends on your tables.
- Retrying at every layer.
- Placing business rules in the gateway or broker.
- Assuming exactly-once behaviour from end to end.
- Having no owner for a dead-letter queue.

## 12. Best practices

- Maintain an interface catalogue with owners.
- Design events for their meaning, not for one consumer.
- Set a timeout on every call.
- Make repetition safe before you add retries.
- Agree acceptable delay with the business, in minutes.
- Carry a trace identifier through calls *and* messages.
- Test the failure of each dependency.

## 13. Interview questions

1. **When would you avoid event-driven design?**
   When the caller needs a current answer, when there is one simple consumer, or when the team cannot yet trace and operate asynchronous flows.
2. **How do you keep data consistent without a distributed transaction?**
   Each service commits locally and publishes through an outbox. Consumers are idempotent. A process with several steps has compensation and a visible state.
3. **A partner system is slow and unreliable. How do you protect ours?**
   Put it behind an adapter, use a queue if the work can wait, set timeouts and a circuit breaker, and agree with the business what customers see meanwhile.
4. **What is wrong with an enterprise service bus?**
   Nothing by itself. Problems start when business logic and all changes pass through one central team. An API gateway can go the same way.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which artifact best shows which applications communicate with each other?
   A) Application Interaction matrix
   B) Value chain diagram
   C) Stakeholder Map
   D) Benefits diagram
   **Answer: A.**
2. The ability of systems to share information and services is called:
   A) Portability  B) Interoperability  C) Scalability  D) Traceability
   **Answer: B.**
3. **Scenario.** A merger brings together two companies with many incompatible systems. Business leaders want a shared customer view. What should the architect do first?
   A) Buy an integration product
   B) Define the business need and required level of interoperability, then assess the current interfaces
   C) Connect every system to every other
   D) Replace all systems
   **Best answer: B.**

## 15. Practical exercise

1. List every connection of one system: direction, content, method and owner.
2. Mark each as query, command or event.
3. For each synchronous call, write what users see when it fails.
4. Find one that could become an event or a local copy.
5. Calculate the worst number of calls that your current retry settings can produce.

**Check:** if you found no connection without an owner, look again at scheduled jobs and file transfers.

## 16. Summary and key takeaways

- Choose the interaction by need, one case at a time.
- No answer does not mean "no".
- Events create independence, and also delay.
- Set timeouts everywhere, and retry in one place.
- Every connection needs an owner.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *ADM Techniques*, interoperability
- [Enterprise Integration Patterns](https://www.enterpriseintegrationpatterns.com/)
- [What do you mean by "Event-Driven"?, Martin Fowler](https://martinfowler.com/articles/201701-event-driven.html)
- [Azure: event-driven architecture style](https://learn.microsoft.com/azure/architecture/guide/architecture-styles/event-driven)
- This guide: [Interoperability in analysing the change](../06-Architecture-Techniques/02-analysing-the-change.md)
