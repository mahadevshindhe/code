# Phase B: Business Architecture

Previous: [Phase A: Architecture Vision](../Phase-A-Architecture-Vision/README.md) | [ADM overview](../README.md) | Next: [Phase C: Information Systems Architectures](../Phase-C-Information-Systems/README.md)

## 1. Topic overview

Phase B describes how the business must operate to achieve the vision. It compares the current and target business, and identifies the gaps that change must close.

This note covers the *phase*. Module 4 will cover Business Architecture as a *domain* in more depth.

## 2. Why it matters

Technology that supports the wrong way of working only makes it permanent. Phase B prevents that. It is also usually the largest skill gap for architects from a Java background, and the one that most distinguishes an Enterprise Architect.

## 3. Key concepts

| Concept | Question | Meridian example |
|---|---|---|
| **Capability** | *What* can the business do? | Claims Assessment |
| **Value stream** | How is *value* created for a stakeholder, end to end? | Settle a Claim |
| **Process** | *How* is the work carried out, step by step? | Approve a claim above the limit |
| **Organization** | *Who* does it? | Claims department |

Capabilities are stable. Processes and organization charts change more often, which makes capabilities a better base for planning.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Business Architecture | A view of the business covering capabilities, end-to-end value delivery, information and organization, and how these relate to strategy | [TOGAF] |
| Business capability | An ability that a business may possess or exchange to achieve a purpose | [TOGAF] |
| Value stream | End-to-end activities that create an overall result for a customer, stakeholder or end user | [TOGAF] |
| Value stage | One step in a value stream, adding value of its own | [Series Guide] |
| Gap analysis | Comparing baseline and target to find what is missing, removed or changed | [TOGAF] |

## 5. Detailed explanation

### Objectives

1. Develop a Target Business Architecture that shows how the enterprise must operate to meet its goals and address stakeholder concerns.
2. Identify candidate roadmap components from the gaps between baseline and target.

### Activities

Phases B, C and D follow the same pattern:

1. Select reference models, viewpoints and tools.
2. Develop the baseline description.
3. Develop the target description.
4. Perform gap analysis.
5. Define candidate roadmap components.
6. Resolve impacts across the Architecture Landscape.
7. Conduct a formal stakeholder review.
8. Finalize the architecture.
9. Create or update the Architecture Definition Document.

The order can vary. Learn this pattern once and you know the outline of three phases.

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Approved Statement of Architecture Work | Refined Phase A deliverables, where needed |
| Architecture Vision | Draft Architecture Definition Document, business sections |
| Principles, goals and drivers | Draft Architecture Requirements Specification, business sections |
| Capability Assessment | Business components of the Architecture Roadmap |
| Existing repository content | |

### Key stakeholders

| Stakeholder | Contribution |
|---|---|
| Business unit heads | Agree the target way of working |
| Operations managers | Explain what really happens today |
| Product owners | Say which capabilities matter to customers |
| Front-line staff | Reveal workarounds that no document shows |
| HR or change management | Assess the effect on roles and skills |

### Artifacts

| Type | Useful examples |
|---|---|
| **Catalogs** | Organization/Actor, Driver/Goal/Objective, Business Service/Function, Business Capabilities, Value Streams |
| **Matrices** | Value Stream/Capability, Capability/Organization, Actor/Role, Business Interaction |
| **Diagrams** | Business Capability Map, Value Stream Map, Organization Map, Process Flow, Functional Decomposition |

For many modernizations, a capability map, one or two value streams and a capability/organization matrix are enough. **[Practice]**

### Decisions made

- Which capabilities to improve, and how far
- Where ways of working should be shared or stay different
- Who owns each capability
- Which activities to stop

### Questions to ask

1. Which capabilities set you apart from competitors?
2. Where do people use spreadsheets or email to get around a system?
3. If two units do the same thing differently, is there a real business reason?
4. Which rule exists only because the old system required it?
5. Who will own this capability after the change?

## 6. Architecture diagrams

### Capability map

```mermaid
flowchart TB
    M["Meridian Insurance"] --> S["Sell"]
    M --> V["Serve"]
    M --> C["Settle claims"]
    S --> S1["Product Configuration<br/>IMPROVE"]
    S --> S2["Quotation"]
    S --> S3["Broker Management"]
    V --> V1["Customer Information<br/>IMPROVE"]
    V --> V2["Policy Administration<br/>CONSOLIDATE"]
    V --> V3["Premium Collection"]
    C --> C1["Claims Intake<br/>IMPROVE"]
    C --> C2["Claims Assessment"]
    C --> C3["Claims Payment"]
```

### Value stream: Settle a Claim

```mermaid
flowchart LR
    A["Report<br/>incident"] --> B["Confirm<br/>cover"]
    B --> C["Assess<br/>loss"]
    C --> D["Agree<br/>settlement"]
    D --> E["Pay<br/>customer"]
```

| Stage | Capabilities used | Problem today |
|---|---|---|
| Report incident | Claims Intake, Customer Information | Phone only, and details typed twice |
| Confirm cover | Policy Administration | Different lookups for Meridian and Northway |
| Assess loss | Claims Assessment | None significant |
| Agree settlement | Claims Assessment | Approval by email |
| Pay customer | Claims Payment, Premium Collection | Waits for the nightly file |

## 7. Real-world enterprise example

### Gap analysis for Meridian

| Capability | Baseline | Target | Gap | Candidate work |
|---|---|---|---|---|
| Product Configuration | Developers change rules in code | Product managers configure standard products | **New** ability and role | Product rules capability, training |
| Customer Information | Four partial records, no owner | One owner and one agreed record | **Changed** ownership and process | Customer data foundation |
| Policy Administration | Two motor operations | One motor operation, some different terms | **Consolidated** | Northway migration |
| Claims Intake | Phone only | Online and phone | **Changed** channel | Digital intake |
| Manual re-entry of claims | Six staff | Not needed | **Removed** | Redeploy staff |

### What the business view revealed

IT had assumed Northway should move fully onto Meridian's processes. Interviews showed that Northway insured classic cars, whose agreed-value terms the standard process could not support. The target became one motor operation with two product types.

If this had been found during data migration, it would have been an expensive surprise.

## 8. Java/Spring Boot implementation perspective

Business Architecture gives you better input for service design. It does not decide the design automatically.

| Business Architecture | May inform | Caution |
|---|---|---|
| Capability | Candidate bounded context | Not always one-to-one |
| Value stream stage | Workflow steps and events | Not each stage needs a service |
| Capability owner | Team and service ownership | An unclear owner predicts trouble |
| Business rule | Domain model or configuration | Ask who changes it, and how often |

One capability can need several services, and one service can support several capabilities. A direct translation of the map into microservices is a common error.

Shared language should reach the code:

```java
// The business distinguishes these terms, so the code does too.
public sealed interface MotorCover permits MarketValueCover, AgreedValueCover {}

record MarketValueCover() implements MotorCover {}

record AgreedValueCover(BigDecimal agreedAmount) implements MotorCover {
    public AgreedValueCover {
        if (agreedAmount == null || agreedAmount.signum() <= 0) {
            throw new IllegalArgumentException("Agreed amount must be positive");
        }
    }
}
```

The classic-car finding from Phase B becomes an explicit type, not a hidden special case. Sealed interfaces require Java 17 or later.

## 9. Azure/cloud implementation perspective

Phase B is independent of cloud products, but its results guide later choices:

| Business finding | Later effect |
|---|---|
| Claims Intake peaks after storms | Elastic scaling is worth paying for |
| Product Configuration changes weekly | Fast, automated deployment is needed |
| Premium Collection is a commodity | Keep it as a package or SaaS |
| Policy Administration must run through January renewals | Higher availability targets, and a change freeze |

These findings justify technology spending in terms the business already accepts.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Standardize processes across units | Lower cost, but may lose valuable local difference |
| Map all capabilities or only those in scope | A full map is reusable. A partial one is faster |
| Capability detail | Two or three levels usually suffice. More becomes a process model |
| Change the business process or customize the package | Process change needs people to adapt. Customization costs more at every upgrade |

## 11. Common mistakes

- Skipping Phase B because "the business already knows its processes".
- Drawing the organization chart and calling it a capability map.
- Naming capabilities after systems, such as "PolicyCore Management".
- Modelling every process in detail.
- Speaking only to managers.
- Copying current processes into the target.

## 12. Best practices

- Name capabilities as nouns, such as *Claims Assessment*. Name value streams as outcomes, such as *Settle a Claim*.
- Start from an industry reference model if you have one, then adapt it.
- Watch the work being done, not only its documentation.
- Mark each important capability as *differentiating* or *commodity*.
- Link every gap to a goal, and drop gaps with no goal.

## 13. Interview questions

1. **What is the difference between a capability and a process?**
   A capability is *what* the business can do, and is fairly stable. A process is *how* it is done, and changes more often. Several processes can support one capability.
2. **How do capabilities help IT planning?**
   They show where systems overlap, which investment supports the strategy, and what can be bought as a commodity.
3. **The business says it has no time for Business Architecture. What do you do?**
   Use one short workshop on one value stream, show a finding they did not expect, and link it to cost or delay. Usefulness earns more time.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which best describes a value stream?
   A) A list of applications by business unit
   B) End-to-end activities that create a result for a stakeholder
   C) The reporting lines of a department
   D) A set of data entities
   **Answer: B.**
2. Which technique identifies items missing between the baseline and target?
   A) Stakeholder mapping  B) Gap analysis  C) Compliance review  D) Business scenarios
   **Answer: B.**
3. **Scenario.** In Phase B you find that two units use different claims processes. The vision assumes a single process, but one unit gives a legal reason for its difference. What is the best action?
   A) Keep the single process, because the vision is approved
   B) Record the requirement, assess its impact, and refine the target and the vision with stakeholders if necessary
   C) Exclude that unit from scope
   D) Leave the matter for Phase G
   **Best answer: B.** The ADM is iterative, and Phase A outputs may be refined. A ignores a legal constraint. C avoids it without authority. D is far too late.

## 15. Practical exercise

1. Draw a capability map with three top-level areas and three capabilities in each.
2. Mark every capability as differentiating or commodity.
3. Choose one value stream and map its stages to capabilities.
4. Build a four-row gap table, including something that should be *removed*.
5. Interview one person who does the work, and note one thing you had wrong.

**Check:** remove all system names from your map. If a capability no longer makes sense, you described an application instead.

## 16. Summary and key takeaways

- Phase B designs how the business should work before systems are chosen.
- Capabilities are stable, so they are a strong basis for planning.
- B, C and D share one pattern: baseline, target, gaps, roadmap components.
- Capabilities inform service boundaries but do not define them.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Phase B
- [TOGAF Series Guide: Business Capabilities, Version 2 (G211)](https://publications.opengroup.org/guides/togaf/g211)
- [TOGAF Series Guide: Value Streams (G178)](https://publications.opengroup.org/guides/togaf/g178)
- [TOGAF Series Guide: Organization Mapping (G206)](https://publications.opengroup.org/guides/togaf/g206)
- [TOGAF Series Guide: Business Capability Planning (G233)](https://publications.opengroup.org/guides/togaf/g233)
