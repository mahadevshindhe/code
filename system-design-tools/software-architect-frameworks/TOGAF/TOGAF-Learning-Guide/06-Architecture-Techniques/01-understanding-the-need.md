# Understanding the Need

[Module index](README.md) | Next: [Analysing the change](02-analysing-the-change.md)

## 1. Topic overview

Four techniques help you understand a problem before you solve it: **architecture principles**, **stakeholder management**, **views and viewpoints**, and **business scenarios**. Earlier notes introduced the first three, so this one concentrates on applying them together in a modernization.

## 2. Why it matters

Technical people usually receive a problem already shaped as a solution: "move to the cloud", "split the monolith". These techniques take you back to the need, without making the sponsor feel challenged. They cost days. Discovering the wrong problem during delivery costs months.

## 3. Key concepts

| Technique | Gives you |
|---|---|
| **Principles** | Rules for choosing when you are not present |
| **Stakeholder management** | Knowledge of who can support, block or be harmed |
| **Viewpoints** | A way to answer each concern |
| **Business scenarios** | A complete, testable story of the need |

A business scenario is wider than a user story. It includes the environment, the people, the systems and the measurable outcome.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Business Scenarios | A technique to identify and understand the business needs that an architecture must address | [Series Guide] |
| Stakeholder map | A record of stakeholders, their concerns and how they will be engaged | [TOGAF] |
| Architecture principle | A general rule for architecture work, intended to last | [TOGAF] |
| SMART | Specific, Measurable, Actionable, Realistic, Time-bound. TOGAF uses it for good scenario outcomes | [Series Guide] |
| "Architecture scenario" | Often used loosely. In TOGAF the named technique is *Business Scenarios* | [Practice] |

A **quality attribute scenario**, used in software architecture, is different. It tests one quality, such as availability, with a stimulus and a measured response.

## 5. Detailed explanation

### Business scenarios

A scenario describes:

1. the **problem** driving the work
2. the business and technical **environment**
3. the desired **objectives**, stated in a SMART way
4. the human **actors** and their roles
5. the computer actors and their roles
6. **who does what**, when, and with what result

Develop it in three rounds: **gather** information, **analyse** it into a draft, and **review** it with the people concerned. Repeat until nobody is surprised.

### Stakeholder management

| Step | Practical advice |
|---|---|
| Identify | Follow the money, the work, the data and the support calls |
| Classify | Power and interest, and also current attitude |
| Plan engagement | Decide what each person must *do*: approve, contribute, accept or know |
| Choose views | One per important concern |
| Revisit | People and positions change. Review at every transition |

Record attitude with care. A document that says "resistant" about a named person will eventually be read by that person. Write the *concern* instead.

### Applying principles

Principles help only when used at the moment of choice:

1. List the two or three that affect this decision.
2. Test each option against them.
3. Record any conflict, and how it was settled.

### Bringing the four together

Scenarios reveal stakeholders. Stakeholders bring concerns. Concerns choose the viewpoints. Principles guide the choices made along the way.

## 6. Architecture diagrams

```mermaid
flowchart TB
    P["Problem statement"] --> G["Gather<br/>interviews, observation, data"]
    G --> A["Analyse<br/>actors, steps, outcomes"]
    A --> R["Review<br/>with the people concerned"]
    R -->|"something is missing"| G
    R -->|"agreed"| O["Requirements, stakeholders<br/>and measures for Phase A or B"]
```

## 7. Real-world enterprise example

### The request

"Give brokers a modern portal."

### The scenario, after two rounds

| Element | Content |
|---|---|
| **Problem** | Brokers telephone Meridian about claims because they cannot see the status |
| **Environment** | 400 broker firms. BrokerPortal supports quotes only. Brokers also use three competitors' portals |
| **Objective** | Reduce broker status calls by 70% within six months of release |
| **Human actors** | Broker, broker support agent, assessor |
| **Computer actors** | BrokerPortal, Claims Service |
| **Main flow** | Broker finds a client's claim, sees its state, the next step and the expected date |
| **Exceptions** | The client has forbidden sharing. The claim is under fraud review |

### What it changed

- The portal's *appearance* was never the problem. It lacked one piece of information.
- The **broker support team** appeared as a stakeholder.
- The fraud exception was new. Showing "under fraud review" could harm an investigation, so the displayed text became "under assessment".
- The solution shrank from a new portal to **one status API and one page**.

### Applying a principle

*One Source for Each Fact* settled the design question. BrokerPortal calls the Claims API and does not keep its own copy of claim status.

## 8. Java/Spring Boot implementation perspective

A good scenario turns directly into an executable check. The fraud exception becomes:

```java
enum BrokerClaimStatus {
    RECEIVED, UNDER_ASSESSMENT, APPROVED, DECLINED, PAID;

    /** Brokers never learn that a claim is under fraud review. */
    static BrokerClaimStatus from(String internalState, boolean fraudReview) {
        if (fraudReview) {
            return UNDER_ASSESSMENT;
        }
        return switch (internalState) {
            case "RECEIVED" -> RECEIVED;
            case "REVIEW", "OPEN" -> UNDER_ASSESSMENT;
            case "APPROVED" -> APPROVED;
            case "DECLINED" -> DECLINED;
            case "PAID" -> PAID;
            default -> throw new IllegalArgumentException(
                    "No broker status for " + internalState);
        };
    }
}
```

Converting inside the Claims Service matters. If the raw value travelled to BrokerPortal to be hidden there, anyone inspecting the network traffic could read it. The state `CLOSED` has no broker text yet, so it fails visibly: the scenario did not say what brokers should see, and someone must decide.

## 9. Azure/cloud implementation perspective

For a cloud migration, include these stakeholders early. They are often forgotten:

| Stakeholder | Concern |
|---|---|
| Procurement and legal | Contract terms, data processing agreements |
| Finance | Change from capital to operating cost |
| Data protection officer | Location, subprocessors, access |
| Existing data centre team | Their future role |
| Internal audit | Evidence and control |

The data centre team holds knowledge you will need. Tell them early and honestly what the change means for them.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Workshop or interviews | Shared understanding against honest individual opinion. Do interviews first for sensitive topics |
| Detailed or brief scenario | Certainty against speed. Stop when new conversations add nothing |
| Wide or narrow involvement | Better support against slower progress |

## 11. Common mistakes

- Writing the scenario alone at a desk.
- Describing the wanted system instead of the current problem.
- Leaving out exceptions.
- Creating the stakeholder map once and never opening it again.
- Quoting a principle to end a discussion rather than explain a choice.

## 12. Best practices

- Watch the work being done at least once.
- Measure the problem before proposing an answer.
- Ask each stakeholder, "Who else should I speak to?"
- Write exceptions with the same care as the main flow.
- Send your notes back to those you interviewed.

## 13. Interview questions

1. **How do you find the real requirement behind a request?**
   Ask what happens today, who is affected and what it costs. Observe the work, write a short scenario, and confirm it. Then compare the request with the need.
2. **How do you handle a powerful stakeholder who opposes the change?**
   Meet privately and learn the reason. It may reveal a real risk. Adjust where justified, make the remaining disagreement clear and let the sponsor decide.
3. **What makes a good business scenario?**
   It describes a real problem in context, with actors, exceptions and a measurable outcome, and those involved recognize it as true.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which technique is most useful for discovering and documenting business requirements in Phase A?
   A) Business scenarios
   B) Architecture compliance review
   C) Architecture partitioning
   D) Transition state table
   **Answer: A.**
2. When should stakeholders be identified?
   A) Only in Phase G
   B) Early, in Phase A, and reviewed as the work continues
   C) After the target architecture is final
   D) Only when a conflict appears
   **Answer: B.**
3. **Scenario.** A sponsor requests a customer mobile app. Interviews suggest that customers mainly want faster claim payments. What should the architect do?
   A) Begin designing the app
   B) Develop a business scenario that describes the problem and desired outcome, and review it with the sponsor
   C) Tell customers that an app will help
   D) Escalate to the Architecture Board
   **Best answer: B.**

## 15. Practical exercise

1. Choose a request phrased as a solution.
2. Interview two people who live with the problem.
3. Write the scenario in the format above, with at least two exceptions.
4. List any stakeholder you discovered along the way.
5. Compare the smallest solution that meets the objective with the original request.

**Check:** if the scenario mentions a product name in its problem statement, rewrite it.

## 16. Summary and key takeaways

- Return to the need before choosing the answer.
- Business scenarios make the need testable.
- Stakeholder work continues to the end of the programme.
- The smallest useful solution is often smaller than the request.

## 17. Further reading and official references

- [Business Scenarios (G176)](https://publications.opengroup.org/guides/togaf/g176)
- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *ADM Techniques*
- This guide: [Principles and vision](../01-Enterprise-Architecture-Fundamentals/03-principles-and-vision.md), and [Stakeholders and viewpoints](../09-Architecture-Views-and-Modelling/01-stakeholders-viewpoints-views.md)
