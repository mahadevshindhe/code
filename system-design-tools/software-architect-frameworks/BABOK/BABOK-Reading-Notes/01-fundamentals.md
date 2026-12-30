# 1. Fundamentals

[Index](README.md) | Next: [Planning and Monitoring](02-planning-and-monitoring.md)

## What business analysis is

**[BABOK]** Business analysis is the practice of enabling change in an enterprise by defining needs and recommending solutions that deliver value to stakeholders.

Three points matter:

- It is about **change**, not only software. A solution may be a new process, a policy or training.
- It starts with a **need**, not a solution.
- Success means **value**, not delivery.

Anyone who does this work is a business analyst in BABOK's sense, whatever their job title. When you ask "why do we need this service?", you are doing business analysis.

## The core concept model (BACCM)

BABOK has six core concepts. Each one is defined by its relationship with the others, and none is more important.

| Concept | Simple meaning | Meridian example |
|---|---|---|
| **Change** | The act of transformation in response to a need | Move claim reporting online |
| **Need** | A problem or opportunity | Customers can report claims only by telephone, in office hours |
| **Solution** | A way of satisfying one or more needs in a context | Online claim form, new process, trained staff |
| **Stakeholder** | A person or group with a relationship to the change, need or solution | Customer, claims handler, regulator |
| **Value** | Worth, importance or usefulness to a stakeholder, in a context | Faster claims, fewer calls |
| **Context** | The circumstances that influence the change | Regulation, shared Oracle database, storm season |

```mermaid
flowchart LR
    Change --- Need
    Need --- Solution
    Solution --- Stakeholder
    Stakeholder --- Value
    Value --- Context
    Context --- Change
    Change --- Solution
    Need --- Stakeholder
    Need --- Value
    Need --- Context
    Change --- Stakeholder
    Change --- Value
    Solution --- Value
    Solution --- Context
    Stakeholder --- Context
```

**Use it as a checklist.** If you cannot fill in all six for your project, you have found the next question to ask. If one changes, check the other five.

## Types of requirement

This is one of the most useful tables in BABOK.

| Type | Answers | Example |
|---|---|---|
| **Business requirement** | Why are we changing? | Reduce claim telephone calls by 50% within 12 months |
| **Stakeholder requirement** | What does this group need? | A customer needs to report a claim at any time |
| **Solution requirement: functional** | What must the solution do? | Accept up to ten photographs with a claim |
| **Solution requirement: non-functional** | How well must it do it? | Confirm a submitted claim within 3 seconds for 95% of requests |
| **Transition requirement** | What is needed only during the change? | Copy open claims from ClaimsDesk before launch |

Stakeholder requirements connect business requirements to solution requirements.

Transition requirements are temporary. Data migration, training and parallel running belong here. Architects often forget them, and then the cutover plan surprises everyone.

## Requirements and designs

| | Requirement | Design |
|---|---|---|
| Focus | The need | The solution |
| Definition | A usable representation of a need | A usable representation of a solution |
| Example | Customers must know the state of their claim | A page showing five claim states, updated by events |

The same statement can be both. "Claims must be stored in Azure Germany West Central" is a design to the business and a requirement to the platform team. BABOK accepts this. What matters is asking **why** until you reach the need.

Note that in BABOK, *design* is not only technical design. It includes process and organization design.

## Stakeholder roles

BABOK lists these common roles. One person may have several.

| Role | Interest |
|---|---|
| Business analyst | Does the analysis work, whatever their title |
| Customer | Uses, or may use, the products or services |
| Domain subject matter expert | Knows the business topic |
| End user | Uses the solution directly |
| Implementation subject matter expert | Builds the solution. **This is usually you** |
| Operational support | Runs the solution each day |
| Project manager | Delivers scope on time and on budget |
| Regulator | Defines and enforces rules |
| Sponsor | Starts the work, and controls budget and scope |
| Supplier | Provides products or services from outside |
| Tester | Checks that the solution meets requirements |

## Business analyst and solution architect

**[Practice]** The work overlaps, and that is healthy.

| Question | Usually led by |
|---|---|
| What problem are we solving? | Business analyst |
| How will we measure success? | Business analyst with sponsor |
| What qualities must the system have? | **Shared** |
| Which options are realistic? | **Shared** |
| How will the system be structured? | Architect |
| Did it deliver value? | Business analyst, with data from your telemetry |

Non-functional requirements are a common gap, because each side thinks the other wrote them. Agree on an owner.

## Common mistakes

- Treating BABOK as a method with steps. It is a body of knowledge to choose from.
- Writing a solution and calling it a need: "We need Kafka."
- Listing only the stakeholders who attend meetings.
- Forgetting transition requirements.

## Check yourself

1. Is "train 200 claims handlers before launch" a functional requirement?
2. A stakeholder says "we need microservices". What do you ask?
3. Name the six core concepts.

<details><summary>Answers</summary>

1. No. It is a transition requirement, because it is needed only for the change.
2. "What will be better when we have them?" Keep asking until you hear a business problem with a cost.
3. Change, need, solution, stakeholder, value, context.

</details>

## Remember

- Need first, solution second, value always.
- Business, stakeholder, solution, transition: every requirement has a type.
- Use the six concepts as a quick project check.
