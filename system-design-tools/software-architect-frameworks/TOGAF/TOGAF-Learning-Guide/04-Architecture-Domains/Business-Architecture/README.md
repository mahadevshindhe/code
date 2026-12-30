# Business Architecture

[Domains index](../README.md) | Next: [Data Architecture](../Data-Architecture/README.md) | Related: [Phase B](../../03-Architecture-Development-Method/Phase-B-Business-Architecture/README.md)

## 1. Topic overview

Business Architecture describes what an organization does, how it creates value, who is involved and how the parts relate. This note explains its building blocks and combines them into the business architecture of an insurance platform.

## 2. Why it matters

These concepts are easy to mix up, and mixed-up concepts produce poor system boundaries. If you treat a department as a capability, your services will need redesign after the next reorganization. Clear business concepts give you boundaries that last.

## 3. Key concepts

| Concept | Answers | Example | How often it changes |
|---|---|---|---|
| **Capability** | What can we do? | Claims Assessment | Rarely |
| **Value stream** | How does a stakeholder receive value? | Settle a Claim | Rarely |
| **Business function** | How do we group work or responsibility? | Claims Management | Sometimes |
| **Process** | What are the steps? | Approve a claim above the limit | Often |
| **Business service** | What do we offer, with what terms? | Claim registration, available at all times | Sometimes |
| **Organization unit** | Who is it, structurally? | Claims department | Often |
| **Actor** | Who or what takes part? | Priya, a broker firm, a payment provider | Often |
| **Role** | In what capacity? | Claims assessor | Sometimes |
| **Business event** | What happened that matters? | Claim reported | Rarely |

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Actor | A person, organization or system that has a role in activities | [TOGAF] |
| Role | The usual or expected function of an actor. One actor may have several | [TOGAF] |
| Business function | Delivers business capabilities, closely aligned to an organization but not necessarily governed by it | [TOGAF] |
| Business service | Supports business capabilities through an explicitly defined interface, governed by an organization | [TOGAF] |
| Event | An organizational state change that triggers processing | [TOGAF] |
| Course of action | Direction and focus given by goals and strategy | [TOGAF] |

## 5. Detailed explanation

### Capabilities

A good capability:

- describes *what*, not *how* or *who*
- appears once in the map
- can be assessed and improved
- would still make sense if a competitor read it

A capability is delivered by a combination of **people, process, information and resources** (including technology). Improving only the technology rarely improves the capability. **[Series Guide]**

### Value streams

A value stream starts with a trigger and ends with value for a stakeholder. Each stage has entry and exit conditions. Connecting stages to capabilities shows where poor capability harms the customer.

A value stream is not a detailed process. If your diagram has decisions and loops, you have moved to process level.

### Processes and functions

Model a process in detail only when it will be changed, automated or audited. Business Process Model and Notation (BPMN) is a common notation, but TOGAF does not require it.

Functions often look like departments. A useful test: *Claims Management* is a function that several departments, or an outside partner, could perform.

### Services and events

A business service is a promise with terms, such as "claims can be registered at any time". An event is a fact in the past tense, such as "Claim registered". Together they form a strong starting point for APIs and messages, once their business meaning is agreed.

### Organization, actors and roles

Map capabilities to organization units to find:

- **shared** capabilities, performed by several units
- **orphan** capabilities, which no one owns
- **overloaded** units, which own too much of the change

Roles, not people or job titles, should drive access rights.

## 6. Architecture diagrams

How the concepts relate:

```mermaid
flowchart TB
    GO["Goal"] -->|"requires"| CA["Capability"]
    VS["Value stream"] -->|"stages use"| CA
    CA -->|"is carried out through"| PR["Process"]
    EV["Business event"] -->|"triggers"| PR
    RO["Role"] -->|"performs"| PR
    AC["Actor"] -->|"takes on"| RO
    OU["Organization unit"] -->|"owns"| CA
    SV["Business service"] -->|"exposes"| CA
```

This is a simplified learning model, not the official TOGAF metamodel.

## 7. Real-world enterprise example

### Business architecture for Meridian's insurance platform

**Step 1. Capability heat map**

| Area | Capability | Importance | Current state | Priority |
|---|---|---|---|---|
| Sell | Product Configuration | Differentiating | Poor | **High** |
| Sell | Quotation | Differentiating | Fair | Medium |
| Sell | Broker Management | Supporting | Good | Low |
| Serve | Customer Information | Differentiating | Poor | **High** |
| Serve | Policy Administration | Essential | Fair, duplicated | Medium |
| Serve | Premium Collection | Commodity | Good | Low |
| Settle | Claims Intake | Differentiating | Poor | **High** |
| Settle | Claims Assessment | Differentiating | Fair | Medium |
| Settle | Claims Payment | Commodity | Fair | Low |

Priority comes from importance *and* condition. Premium Collection is essential to survival, but it already works.

**Step 2. Capability ownership**

| Capability | Owner today | Finding | Target owner |
|---|---|---|---|
| Customer Information | None | Orphan | Head of Customer Service |
| Policy Administration | Policy Operations, Northway | Shared without agreement | Policy Operations |
| Product Configuration | IT, in effect | Wrong owner | Product Management |

IT had become the real owner of product rules because only developers could change them. That finding explained the slow launches better than any technical analysis.

**Step 3. Actors and roles for claims**

| Actor | Role | May do |
|---|---|---|
| Customer | Claimant | Report a claim and see its progress |
| Broker firm | Representative | Report a claim for a customer |
| Employee | Assessor | Assess, and approve up to a limit |
| Employee | Senior assessor | Approve above the limit |
| Payment provider | Payment agent | Pay an approved claim |

One employee may hold both assessor roles, but **no one may approve their own assessment above the limit**. This rule comes from the business and will become an access rule in the application.

**Step 4. Events that matter**

| Event | Who needs to know |
|---|---|
| Claim registered | Claims, Customer Service |
| Claim approved | Payment, Customer |
| Policy cancelled | Billing, Claims, Broker |
| Customer details changed | Policy, Claims, Billing |

These four lines became the first draft of Meridian's event catalogue.

## 8. Java/Spring Boot implementation perspective

| Business concept | Where it may appear in code |
|---|---|
| Capability | Bounded context or module |
| Business service | API operation |
| Business event | Event type, named in the past tense |
| Role | Authority checked at the service |
| Business rule | Domain object, not a controller |

The separation rule from step 3, in the domain model:

```java
final class ClaimApproval {

    private final BigDecimal seniorLimit;

    ClaimApproval(BigDecimal seniorLimit) {
        this.seniorLimit = seniorLimit;
    }

    boolean mayApprove(BigDecimal amount, String assessedBy, String approver,
                       boolean approverIsSenior) {
        if (amount.compareTo(seniorLimit) <= 0) {
            return true;
        }
        return approverIsSenior && !approver.equals(assessedBy);
    }
}
```

The caller must already have confirmed that the approver is an assessor. The class can be read and checked by a claims manager, which is a good sign that the code follows the business.

## 9. Azure/cloud implementation perspective

Business structure affects cloud organization more than many teams expect:

| Business information | Cloud use |
|---|---|
| Capability owner | Tag, budget owner and support contact |
| Role | Microsoft Entra group or application role |
| Importance | Service tier and recovery target |
| Commodity capability | Candidate for SaaS |

Avoid structuring subscriptions around department names. After a reorganization, renaming departments is easy, but moving resources is not.

## 10. Architecture decisions and trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Capability map source | **Industry model:** fast and complete, but generic | **Own workshops:** fits well, slower, may repeat existing thinking |
| Assessment | **Simple rating:** quick, subjective | **Measured:** credible, needs data |
| Shared capability | **One owner:** clear, less local control | **Federated:** flexible, needs coordination |
| Process detail | **Outline:** stays current | **Full model:** needed for automation or audit |

## 11. Common mistakes

- Using *capability*, *function* and *process* as synonyms.
- Building the map from the organization chart or the system list.
- Creating hundreds of capabilities that nobody uses.
- Rating everything as high priority.
- Naming events as commands, such as "Update Customer".
- Finishing the map and never using it in a funding decision.

## 12. Best practices

- Limit the first map to about 10 to 25 capabilities at the working level. **[Practice]**
- Have a business leader present the map, not IT.
- Combine importance and condition when setting priority.
- Resolve orphan ownership before starting technology work.
- Keep a short glossary of agreed business terms.

## 13. Interview questions

1. **How do you create a capability map?**
   Start with an industry model or strategy documents, draft two levels, refine it with business leaders, assign owners, then assess importance and condition. Use it at once in a real decision.
2. **What is the difference between a value stream and a business process?**
   A value stream shows value from the stakeholder's view, at a high level. A process shows how work is done in detail. Several processes may support one stage.
3. **How does Business Architecture influence microservice boundaries?**
   Capabilities and language suggest candidate boundaries. Data ownership, rate of change, team structure and transaction needs then confirm or correct them.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. An organizational state change that triggers processing is:
   A) A role  B) An event  C) A capability  D) A function
   **Answer: B.**
2. Which statement about actors and roles is correct?
   A) Each actor has exactly one role
   B) A role is always a job title
   C) An actor may perform several roles
   D) Only people can be actors
   **Answer: C.** Organizations and systems can also be actors.
3. **Scenario.** A capability assessment shows that a strategically important capability has no owner. A project to replace its system is about to start. What should you recommend?
   A) Start the project, and assign ownership later
   B) Agree business ownership first, because requirements and decisions depend on it
   C) Make IT the permanent owner
   D) Remove the capability from the map
   **Best answer: B.**

## 15. Practical exercise

1. Build a map with 10 to 15 capabilities for a bank or an insurer.
2. Rate importance and condition, then choose only three priorities.
3. Assign owners and mark orphans.
4. List five business events in the past tense, with who needs them.
5. Write one separation-of-duties rule.

**Check:** ask someone to place three real projects on your map. A project that fits nowhere shows either a missing capability or a questionable project.

## 16. Summary and key takeaways

- Capabilities say *what*, processes say *how*, and organization says *who*.
- Priority comes from importance and condition together.
- Missing ownership is often the real cause of a "technology" problem.
- Business events and roles carry directly into good system design.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Content*
- [Business Capabilities, Version 2 (G211)](https://publications.opengroup.org/guides/togaf/g211)
- [Value Streams (G178)](https://publications.opengroup.org/guides/togaf/g178)
- [Organization Mapping (G206)](https://publications.opengroup.org/guides/togaf/g206)
- [Business Models (G18A)](https://publications.opengroup.org/guides/togaf/g18a)
