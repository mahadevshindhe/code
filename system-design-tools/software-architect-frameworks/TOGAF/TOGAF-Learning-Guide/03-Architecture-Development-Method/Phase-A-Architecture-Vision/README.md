# Phase A: Architecture Vision

Previous: [Preliminary Phase](../Preliminary-Phase/README.md) | [ADM overview](../README.md) | Next: [Phase B: Business Architecture](../Phase-B-Business-Architecture/README.md)

## 1. Topic overview

Phase A starts an architecture cycle. It agrees the problem, stakeholders, scope and intended outcome, and obtains approval to do the detailed work.

## 2. Why it matters

This is the cheapest point at which to change direction. An hour spent finding that two executives want different things can save months. For a Solution Architect, it is also where you gain the most influence: later phases optimize an answer, while Phase A chooses the question.

## 3. Key concepts

- **Concern:** something a stakeholder cares about, such as cost, risk or workload.
- **Value proposition:** why the target is worth its cost and disruption.
- **Readiness:** whether the organization can absorb the change.
- **Agreement to proceed:** Phase A ends with a decision, not just a document.

## 4. TOGAF terminology

| Term | Meaning (paraphrased) | Label |
|---|---|---|
| Architecture Vision | High-level view of the target and the value it brings | [TOGAF] |
| Statement of Architecture Work | Scope, approach, plan and acceptance criteria for the architecture work | [TOGAF] |
| Capability Assessment | An evaluation of business, IT and architecture capability, and readiness to change | [TOGAF] |
| Communications Plan | Who needs to know what, when and how | [TOGAF] |
| Business scenario | A technique for finding and expressing business requirements in context | [TOGAF] |

**Request and Statement of Architecture Work are easy to confuse.** The sponsor's *request* asks for work. The *statement* is the architect's agreed response.

## 5. Detailed explanation

### Objectives

1. Develop a high-level vision of the capabilities and business value the architecture will deliver.
2. Obtain approval for a Statement of Architecture Work.

### Activities

1. Establish the architecture project.
2. Identify stakeholders, concerns and business requirements.
3. Confirm business goals, drivers and constraints.
4. Evaluate capabilities.
5. Assess readiness for business transformation.
6. Define scope.
7. Confirm architecture and business principles.
8. Develop the Architecture Vision.
9. Define the value propositions and KPIs of the target.
10. Identify transformation risks and how to reduce them.
11. Develop the Statement of Architecture Work and secure approval.

### Inputs and outputs

| Inputs | Outputs |
|---|---|
| Request for Architecture Work | Approved Statement of Architecture Work |
| Business principles, goals and drivers | Refined principles, goals and drivers |
| Organizational Model for Enterprise Architecture | Capability Assessment |
| Tailored Architecture Framework | Architecture Vision |
| Existing repository content | Draft Architecture Definition Document, at a high level |
| | Communications Plan |

### Key stakeholders

| Stakeholder | Typical concern | Show them |
|---|---|---|
| Sponsor | Value, cost, risk | One-page vision |
| Business unit heads | Disruption, control | Capability impact |
| Finance | Investment and timing | Benefits with assumptions |
| Risk and compliance | Obligations | Constraints and risk list |
| Delivery and operations | Feasibility | Solution concept diagram |

### Artifacts

Common choices are the Stakeholder Map matrix, Business Model diagram, Business Capability Map, Value Stream Map, Value Chain diagram and Solution Concept diagram. Select those that support the approval decision.

### Decisions made

- Is the problem worth solving now?
- What is in scope and out of scope?
- Which outcomes define success?
- Which risks are accepted?

### Questions to ask

1. What happens if we do nothing for two years?
2. Who loses something if this succeeds?
3. Which constraint is truly fixed, and which is only assumed?
4. How will we know it worked, and who will measure it?
5. What has already been tried, and why did it fail?

## 6. Architecture diagrams

A solution concept diagram shows the idea, not the design:

```mermaid
flowchart LR
    CU["Customers"] --> SS["Self-service"]
    BR["Brokers"] --> BS["Broker sales"]
    SS --> CV["Single customer view"]
    BS --> PC["Product configuration"]
    BS --> CV
    PC --> PA["Policy administration"]
    CV --> PA
    CV --> CL["Claims"]
    PA --> BL["Billing<br/>(unchanged)"]
    CL --> BL
```

No technologies appear, and the unchanged part is labelled. That stops two common arguments before they begin.

## 7. Real-world enterprise example

### The original request

Meridian's CIO asked for "a plan to move PolicyCore to microservices on Azure". That is a solution, not a problem.

### Reframing

| Asked | Learned |
|---|---|
| Why now? | A competitor launches products in weeks |
| What makes launches slow? | Product rules are in code, and all changes share one release |
| Who else is affected? | Claims, because it reads the same tables |
| What must not break? | The renewal peak in January |

### Vision summary

| Element | Agreed content |
|---|---|
| Problem | Product launches take nine months, and customers cannot see all policies |
| Outcome | Six-week launches, and 80% of service requests online |
| In scope | Policy, claims, customer and Northway motor |
| Out of scope | Replacing BillingHub |
| Main constraint | No major cutover from December to February |
| Largest risk | Quality of Northway customer data |
| Readiness concern | Few people understand the older PolicyCore code |

### The disagreement it exposed

Sales wanted product speed first. Claims wanted the shared database removed first. Phase A did not hide the conflict. The sponsor chose customer data as the first step, because both goals needed it, and recorded the reason.

## 8. Java/Spring Boot implementation perspective

Your technical knowledge tests whether the vision is realistic. Bring evidence, not a design:

- **Where change happens:** Git history shows which PolicyCore modules change most. That tells you whether product rules really are the bottleneck.
- **Lead time:** pipeline data shows whether delay comes from coding, testing or approval.
- **Coupling:** a list of tables used by more than one application.
- **Upgrade effort:** moving from Java 8 to a current version with Spring Boot 3 or later involves the `javax` to `jakarta` package change, which affects many libraries.

A simple first look at change frequency:

```bash
git log --since="12 months ago" --name-only --pretty=format: -- src/main/java \
  | sed '/^$/d' | sort | uniq -c | sort -rn | head -20
```

If most launch time is spent waiting for approval, new services will not deliver a six-week launch.

## 9. Azure/cloud implementation perspective

At this stage, confirm only what could change the decision:

- Does regulation allow this data in the intended region?
- Is there an approved landing zone, or must one be built first?
- Is there a rough cost range, including running old and new systems together?
- Do the teams have cloud operating skills?

Leave choices such as AKS or App Service until Phases D and E.

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Broad or narrow scope | Broad finds more overlap. Narrow gets approved and delivered sooner |
| Ambitious or cautious target | Ambition attracts support. Caution protects credibility |
| Resolve conflict now or later | Now is uncomfortable. Later is more expensive |
| More analysis or earlier approval | Ask whether more detail would change the decision |

## 11. Common mistakes

- Accepting a requested technology as the goal.
- Inviting only supporters to workshops.
- Writing the vision as a list of projects.
- Hiding risks to win approval.
- Setting outcomes without a baseline measurement.
- Leaving the phase without a clear, recorded approval.

## 12. Best practices

- Meet important stakeholders one at a time before the workshop.
- Write what is out of scope as clearly as what is in.
- State assumptions and name who will check each one.
- Fit the vision on one or two pages.
- Define what would cause you to stop.

## 13. Interview questions

1. **A sponsor asks for microservices. How do you respond?**
   Ask which outcome they expect and what blocks it today. Check with evidence. Microservices may be right, but the vision should state the outcome so that alternatives can be compared fairly.
2. **How do you handle two executives with conflicting goals?**
   Make the conflict explicit, show the consequences of each option, look for a step both need, and ask the shared sponsor to decide. Record it.
3. **What makes a good Architecture Vision?**
   A non-technical sponsor can repeat it, disagree with it and measure it.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which document obtains formal agreement to the scope and approach of architecture work?
   A) Request for Architecture Work
   B) Statement of Architecture Work
   C) Architecture Contract
   D) Implementation and Migration Plan
   **Answer: B.**
2. Which technique helps discover business requirements by describing the problem, environment, actors and desired outcomes?
   A) Gap analysis
   B) Business scenarios
   C) Architecture compliance review
   D) Migration planning
   **Answer: B.**
3. **Scenario.** You prepare a vision for replacing a claims system. The sponsor is keen, but the claims operations manager has not been involved and is known to object. Approval is due next week. What is the best action?
   A) Obtain approval, then involve the manager in Phase B
   B) Meet the manager, record their concerns, and update the vision and stakeholder map before approval
   C) Ask the sponsor to instruct the manager to cooperate
   D) Remove claims operations from the scope
   **Best answer: B.** A leaves a major concern out of the decision. C may gain compliance but not information. D misrepresents the change.

## 15. Practical exercise

Using Meridian or a project you know:

1. Rewrite a technology request as a business problem.
2. List six stakeholders, with one concern each.
3. Draw a solution concept diagram without technology names.
4. Write a one-page vision.
5. Write three acceptance criteria for the *architecture work* itself, not for the final system.

**Check:** ask someone outside IT to explain the vision back to you. Correct whatever they misunderstand.

## 16. Summary and key takeaways

- Phase A agrees the question before anyone designs the answer.
- Its result is an approved Statement of Architecture Work.
- Conflict found here is useful, and cheap to resolve.
- Technical evidence tests the vision, but should not take it over.

## 17. Further reading and official references

- [TOGAF Standard, 10th Edition](https://publications.opengroup.org/c220): *Architecture Development Method*, Phase A
- [TOGAF Series Guide: Business Scenarios (G176)](https://publications.opengroup.org/guides/togaf/g176)
- This guide: [Principles and vision](../../01-Enterprise-Architecture-Fundamentals/03-principles-and-vision.md)
