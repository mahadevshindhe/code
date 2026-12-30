# Agile Enterprise Architecture

[Module index](README.md) | Next: [Continuous architecture and DevOps](02-continuous-architecture-and-devops.md)

## 1. Topic overview

This note explains how to use the ADM **iteratively**, and how **architecture runway**, **architecture backlog** and light **governance** support Agile teams, including those that use Scrum or SAFe.

## 2. Why it matters

If architecture arrives after the team has started, it is a complaint. If it arrives a year before, it is a guess. Agile Enterprise Architecture aims for *just enough, just in time*: a stable direction with details decided near the moment they are needed.

## 3. Key concepts

- **Intentional architecture:** the few decisions made ahead, because they are shared or hard to reverse.
- **Emergent design:** what teams discover while building.
- **Runway:** enough technical foundation for the next features, without delay.
- **Enabler:** work that prepares for later features.
- **Last responsible moment:** the latest time to decide before waiting costs more than deciding.

## 4. TOGAF terminology

| Term | Meaning | Label |
|---|---|---|
| Iteration in the ADM | Cycling around, between and within phases | [TOGAF] |
| Architecture levels | Strategic, segment and capability | [TOGAF] |
| Applying the TOGAF ADM using Agile Sprints (G210) | Guidance on agile delivery | [Series Guide] |
| Enabling Enterprise Agility (G20F) | Guidance on supporting an agile enterprise | [Series Guide] |
| Architectural Runway, Enabler, PI Planning, Agile Release Train | SAFe terms | [Practice] |
| Sprint, Product Owner | Scrum terms | [Practice] |

## 5. Detailed explanation

### Iterative ADM

TOGAF describes cycles of iteration **[TOGAF]**:

| Cycle | Phases mainly involved |
|---|---|
| Architecture Capability | Preliminary, A |
| Architecture Development | B, C, D |
| Transition Planning | E, F |
| Architecture Governance | G, H |

In practice, decide *how much* at each level:

| Level | Horizon | Detail | Changes |
|---|---|---|---|
| **Strategic** | Three years | One page | Yearly |
| **Segment** | A year | Boundaries, principles, main risks | Quarterly |
| **Capability** | Weeks to months | Decisions for the next increment | Every few weeks |

Do not run a complete ADM cycle in each sprint. A sprint delivers *within* an architecture. It may show that the architecture needs to change.

### What to decide early

| Decide early | Let teams decide |
|---|---|
| Ownership of shared data | Class and package design |
| Boundaries between teams | Libraries from the approved list |
| Identity and security approach | Test approach |
| Event and API conventions | Internal storage structure |
| Anything expensive to reverse | Anything a team can change in a day |

### Runway

| Too little | Too much |
|---|---|
| Teams stop and wait for the platform | Months of foundation without a user |
| Each builds its own answer | Built for needs that never come |

A good test: *name the feature that will use this within the next two or three increments.* If you cannot, wait.

### Architecture backlog

Keep architecture work visible. Items may be decisions, enablers, risks to examine, or debt.

| Field | Example |
|---|---|
| Item | Decide how cover history reaches Claims |
| Needed for | Online intake, all products |
| Needed by | End of June |
| Cost of being late | Release moves by two months |
| Owner | Policy Solution Architect |
| Done when | ADR accepted and contract test runs |

It should be part of the normal backlog, and not a separate list that competes for attention. *Needed by* and *cost of being late* make it possible for a product owner to give it a fair place.

### Architects in Scrum

| Event | Contribution |
|---|---|
| Refinement | The main place. Raise risks and options early |
| Planning | Seldom needed, if refinement worked |
| Review | See the real result, listen |
| Retrospective | When invited. Ask what architecture made difficult |

Scrum has no architect role. The architect helps the team, and does not approve its sprints.

### Architects in SAFe

| Level | Activity |
|---|---|
| Portfolio | Enterprise Architect helps to shape strategic themes and enabler epics |
| Train | System Architect guides the solution and the runway |
| PI Planning | Presents the architecture vision, and helps with dependencies |
| System demo | Checks the integrated result |

Role names change between SAFe versions **[Verify]**.

### Governance at Agile speed

| Instead of | Use |
|---|---|
| Approval gate before each release | Agreed limits, automated checks |
| Large design document | Short vision, ADRs |
| Monthly board for everything | Advice within two days, board for exceptions |
| Review at the end | Conversation in the first week |

## 6. Architecture diagrams

```mermaid
flowchart TB
    ST["Strategic direction<br/>yearly"] --> SE["Segment architecture<br/>quarterly"]
    SE --> BL["Shared backlog:<br/>features, enablers, decisions"]
    BL --> SP["Sprints"]
    SP --> RE["Working software<br/>and evidence"]
    RE -->|"small learning"| BL
    RE -->|"a boundary is wrong"| SE
    RE -->|"an assumption is wrong"| ST
```

Feedback goes to the level that can use it. Most of it stays near the team.

## 7. Real-world enterprise example

### WP5 as increments

The Claims team works in two-week sprints. The architecture work looked like this:

| Time | Architecture work | Amount |
|---|---|---|
| Before the start | Vision, boundaries, REQ-021 to REQ-027, contract | Two weeks, two people |
| Sprint 1 | Test migration of 2,000 records, ADR-018 | Team and architect |
| Sprints 2 to 5 | Refinement, small ADRs | About three hours a week |
| Before online release | Evidence review | Half a day |
| After removal of old access | Lessons, repository update | Half a day |

### An enabler that was refused, then accepted

The team asked for three sprints to "build the event framework". The product owner refused. The architect rewrote it:

> *Without reliable events, a cover change may be missed, and we may pay a claim that is not covered. We need five days for the outbox and duplicate check. It will be used by the first feature in sprint 3.*

It was accepted the same day. The work was smaller, and the reason was a business reason.

### Quarterly planning

Architects bring one page to each planning event: what changed in the direction, decisions needed this quarter, and known dependencies. In the first quarter this page prevented two teams from building separate notification services.

## 8. Java/Spring Boot implementation perspective

| Agile need | Technical support |
|---|---|
| Change the design cheaply | Modules with clear interfaces, good tests |
| Release unfinished work safely | Feature flags, with an owner and an end date |
| Change the database without a stop | Expand, migrate, contract, with Flyway or Liquibase |
| Delay a decision | A port, when there is a real uncertainty |
| Learn quickly | A thin complete slice through all layers |

**Expand, migrate, contract** in practice:

1. Add the new column. Old code ignores it.
2. Write both. Fill old rows.
3. Read the new one.
4. Remove the old column in a *later* release.

Each step can be deployed and reversed alone. That is architecture for agility.

## 9. Azure/cloud implementation perspective

| Need | Option |
|---|---|
| Runway | Landing zone, service template, self-service environments |
| Backlog | Azure Boards or GitHub Issues, in the team's own project |
| Feature flags | Azure App Configuration |
| Short-lived test environments | Infrastructure as code, deleted automatically |
| Direction on one page | A wiki page linked from every team's board |

## 10. Architecture decisions and trade-offs

| Decision | Trade-off |
|---|---|
| Decide now or later | Certainty for others against better knowledge |
| Architect in the team or shared | Context against wider view |
| Fixed share for enablers, or case by case | Protection against justification |
| Common or free practices | Movement between teams against local fit |

## 11. Common mistakes

- One complete ADM cycle per sprint.
- Using "emergent" as a reason to avoid shared decisions.
- Building runway for years ahead.
- Keeping a hidden architecture backlog.
- Attending every ceremony, and influencing none.
- Measuring architects by documents produced.

## 12. Best practices

- Fix direction and boundaries, and leave the rest open.
- Describe enablers by the business risk or feature they support.
- Put architects in refinement.
- Give each deferred decision a date.
- Use evidence from working software to update the architecture.

## 13. Interview questions

1. **How do you use TOGAF in an Agile organization?**
   Light strategic direction yearly, segment decisions quarterly, and details with the teams. I tailor the documents and automate the checks.
2. **How much architecture is enough before starting?**
   Enough to know the goal, the boundaries, the main risks and the decisions that are hard to reverse. For one increment this may be days or two weeks.
3. **A product owner refuses all technical work. What do you do?**
   Show the cost of being late, connect the work to a feature or risk, make it smaller, and let the product owner choose with real information. If the risk is serious, make sure its owner accepts it openly.

## 14. Certification-oriented questions

These are original study questions, not real exam items.

1. Which statement about iteration in the ADM is correct?
   A) The ADM must be followed once, in strict order
   B) Iteration can occur across the whole ADM, between phases and within a phase
   C) Only Phase B may be repeated
   D) Iteration needs approval from The Open Group
   **Answer: B.**
2. Phases E and F belong mainly to which iteration cycle?
   A) Architecture Capability
   B) Architecture Development
   C) Transition Planning
   D) Architecture Governance
   **Answer: C.**
3. **Scenario.** Agile teams complain that the architecture process takes three months before they can start. What is the best response?
   A) Remove architecture from Agile projects
   B) Tailor the ADM: agree the vision and key constraints quickly, then develop details in iterations with the teams
   C) Ask the teams to wait
   D) Produce the same documents with more people
   **Best answer: B.**

## 15. Practical exercise

1. List the decisions made in your last project. Mark each as too early, too late or right.
2. Write five architecture backlog items with *needed by* and *cost of being late*.
3. Choose one enabler, and rewrite it so that a product owner would accept it.
4. Write your architecture direction on one page.

**Check:** ask a team member to explain the direction from memory. If they cannot, the page is too long or too vague.

## 16. Summary and key takeaways

- Decide early what is shared or hard to reverse.
- Keep runway just ahead of real features.
- Make architecture work visible in the normal backlog.
- Refinement is where architects help most.
- Working software is the best evidence.

## 17. Further reading and official references

- [Applying the TOGAF ADM using Agile Sprints (G210)](https://publications.opengroup.org/guides/togaf/g210)
- [Enabling Enterprise Agility (G20F)](https://publications.opengroup.org/guides/togaf/g20f)
- [The Scrum Guide](https://scrumguides.org/)
- [SAFe: Architectural Runway](https://framework.scaledagile.com/architectural-runway)
