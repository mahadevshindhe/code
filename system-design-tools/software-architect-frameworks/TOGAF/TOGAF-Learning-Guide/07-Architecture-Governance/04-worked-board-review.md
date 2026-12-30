# Worked Review: A Spring Boot Microservices Proposal

Previous: [Decisions, exceptions and technical debt](03-decisions-exceptions-technical-debt.md) | [Module index](README.md)

This is a complete example of an Architecture Board review at Meridian. Everything in it is fictional. Try to find the problems yourself after reading the submission, before you look at the findings.

**Contents**
1. [The submission](#1-the-submission)
2. [Your turn](#2-your-turn)
3. [Findings](#3-findings)
4. [The discussion](#4-the-discussion)
5. [The decision](#5-the-decision)
6. [Follow-up](#6-follow-up)
7. [Lessons](#7-lessons)

---

## 1. The submission

| | |
|---|---|
| **Work package** | WP4, Product Configuration |
| **Goal** | G1, launch a standard product in six weeks |
| **Team** | Seven people, one team |
| **Service tier** | Proposed as Tier 2 |
| **Asks for** | Approval to start building |

### Summary from the team

Product managers will configure insurance products in a new user interface. Rules will no longer be Java code in PolicyCore. The solution uses five Spring Boot microservices on the shared platform.

### Proposed design

```mermaid
flowchart LR
    UI["Product manager UI"] --> CAT["Catalogue<br/>service"]
    QU["Quotation"] -->|"price request"| PRI["Pricing<br/>service"]
    PRI --> RUL["Rule<br/>service"]
    RUL --> CAT
    CAT --> APP["Approval<br/>service"]
    APP --> PUB["Publishing<br/>service"]
    CAT --> DB[("One shared<br/>PostgreSQL schema")]
    PRI --> DB
    RUL --> DB
    APP --> DB
    PUB --> DB
```

### Details

- All calls between services use synchronous REST.
- Product managers write rules as Spring Expression Language (SpEL) text, for example `driver.age < 25 ? 1.4 : 1.0`.
- A published change takes effect immediately.
- Quotation calls Pricing for each quote.
- The team includes load test results for Pricing alone: 300 requests per second.

---

## 2. Your turn

Spend ten minutes on these questions before you continue:

1. How many teams will change these services, and how often separately?
2. What happens to quotations if the Approval service fails?
3. What else could a product manager write in a SpEL expression?
4. A customer complains about a quote from three months ago. Can Meridian explain the price?
5. Is Tier 2 right?
6. What is *good* about this proposal?

---

## 3. Findings

The reviewers shared these with the team two days before the meeting.

### What is good

- It addresses the real cause of slow launches.
- Product managers were involved in the design.
- It uses the standard platform, API format and monitoring.

> Begin with strengths. They are part of an accurate assessment, and they tell the team what to keep.

### F1. Unsafe rule execution: **must fix**

SpEL is a powerful language. With Spring's default evaluation context, an expression can reach Java types and run code on the server:

```java
String input = "T(java.lang.Runtime).getRuntime().availableProcessors()";
ExpressionParser parser = new SpelExpressionParser();

// Default context: the expression reaches java.lang.Runtime and runs.
Object result = parser.parseExpression(input).getValue(new StandardEvaluationContext());

// Restricted context: the type reference is refused with an exception.
EvaluationContext restricted = SimpleEvaluationContext.forReadOnlyDataBinding().build();
parser.parseExpression(input).getValue(restricted);
```

The example is harmless, but the same path could run any command. One stolen product manager account would be enough.

`SimpleEvaluationContext` blocks this route, but it still accepts free text that is hard to validate, test and explain. **Recommendation:** store rules as structured data, such as decision tables with defined fields, operators and value limits.

### F2. Quotes cannot be explained later: **must fix**

Changes take effect at once, and no version is recorded. Meridian must be able to explain a past price to a customer or regulator.

**Recommendation:** make published product versions unchangeable, give each a start date, and store the version identifier with every quote.

### F3. Five services for one team: **must fix**

| Test | Result |
|---|---|
| Separate teams? | No, one team |
| Separate release needs? | No, the team expects to release them together |
| Separate data? | No, one shared schema |
| Different scaling? | Only Pricing |

This would be a distributed monolith: the cost of microservices without their independence. It also departs from the approved target, which has **one Product component**.

The chain also reduces availability. If each of five services is available 99.9% of the time and all are needed, the result is about 99.5%, or roughly 3.6 hours of downtime in 30 days instead of 43 minutes.

**Recommendation:** one Spring Boot application with five modules, and Spring Modulith checks at the boundaries.

### F4. Wrong service tier: **must fix**

Every quote needs a price. Quotation belongs to Policy, which is Tier 1, so its critical dependency cannot be Tier 2.

**Recommendation:** either raise Pricing to Tier 1, or remove the runtime dependency.

### F5. Load test covers only one part: **fix before release**

300 requests per second was measured without the calls to Rule and Catalogue. The result does not represent a real quote.

### F6. Approval steps: **advice**

One person can write *and* approve a rule. Consider the same separation of duties that Claims uses.

### Summary

| Finding | Severity | Related rule |
|---|---|---|
| F1 | Must fix | Security standard: no execution of user-supplied code |
| F2 | Must fix | REQ-031, explain any quote for seven years |
| F3 | Must fix | Target Architecture. Principle: *Changes Can Be Released Independently* |
| F4 | Must fix | Service tier standard |
| F5 | Before release | Tier 1 evidence |
| F6 | Advice | Internal control guidance |

---

## 4. The discussion

| Speaker | Point |
|---|---|
| **Team lead** | "We chose five services so that we can scale Pricing on its own." |
| **Lead architect** | "How large is the difference in load?" |
| **Team lead** | "We assumed it. We have not measured it." |
| **Platform lead** | "You could run more copies of one application. Its memory use is small." |
| **Head of Policy Operations** | "If this fails, do brokers stop selling?" |
| **Team lead** | "In this design, yes." |
| **Solution architect** | "Policy could keep a copy of the published version. Then a quote would need no call at all." |
| **Security lead** | "I need F1 solved before any code that evaluates rules is written." |
| **Product manager** | "Would tables be less flexible for us?" |
| **Team lead** | "For about 90% of today's rules, tables are enough. Special cases would still need a developer." |
| **Product manager** | "That is acceptable, if I know which cases." |
| **Chair** | "Do we agree on the purpose of the work? Yes. Then we are deciding the shape and the conditions." |

Three things worked well here:

- The lead architect asked for evidence, instead of giving an opinion.
- A business member asked the question that mattered most.
- The best idea, the published copy, came from the *conversation* and was in neither the submission nor the findings.

---

## 5. The decision

**Decision record AB-2028-14**

| | |
|---|---|
| **Result** | **Approved with conditions** |
| **Purpose and scope** | Approved as submitted |
| **Date** | 2028-04-25 |

### Conditions

| # | Condition | Owner | Due | Evidence |
|---|---|---|---|---|
| 1 | Rules stored as structured data. No free-text expressions | Team lead | Before rule code is written | Design reviewed by the security lead |
| 2 | Published versions are unchangeable, and each quote stores the version | Team lead | First release | Automated test |
| 3 | One application with verified modules | Team lead | First release | Spring Modulith check in the build |
| 4 | Policy keeps a local copy of published products, received through events | Policy and Product architects | First release | Failure test: quotes work with Product down |
| 5 | Load test of a complete quote | Team lead | Before release | Report |

### Reasons

- The goal and approach to the business problem are sound.
- One team, one release cycle and shared data do not justify five deployments.
- A local copy lets Product remain Tier 2, because quotation no longer depends on it at runtime.

### Not required

- F6 is advice. The product manager will decide after the first month of use.
- The board does not prescribe the module design.

### Revisit if

- a second team takes responsibility for part of Product
- measured load shows that one part needs very different scaling

The team may start immediately on everything that condition 1 does not affect. **ADR-021** records the choice of one modular application.

### Revised design

```mermaid
flowchart LR
    UI["Product manager UI"] --> PA
    subgraph PA["Product application, Tier 2"]
        M1["Catalogue"] --> M2["Rules as tables"]
        M2 --> M3["Approval"]
        M3 --> M4["Publishing"]
    end
    PA --> DB[("Product<br/>database")]
    M4 -->|"product version published"| ES["Event stream"]
    ES --> PO
    subgraph PO["Policy application, Tier 1"]
        Q["Quotation and pricing"] --> LC[("Local copy of<br/>published versions")]
    end
```

> **What does this make worse?** A new product reaches quotation after a short delay instead of immediately, and pricing logic now runs inside Policy. Both were accepted. Versions have a start date, so the delay does not matter to customers.

---

## 6. Follow-up

| When | Result |
|---|---|
| Two weeks later | Condition 1 design accepted |
| Month 4 | Failure test passed: 500 quotes with Product stopped |
| Month 5 | Load test: 260 complete quotes per second. Requirement: 150 |
| Month 6 | Released. Nine of ten new rule changes needed no developer |

The board also examined itself. The review found the five-service design *after* six weeks of work. The team had not known that the target contained one component. The architects now hold a 30-minute conversation with each team in its first week.

---

## 7. Lessons

| Lesson | Shown by |
|---|---|
| Judge the purpose and the design separately | The purpose was approved, while the design changed |
| Ask for evidence before giving opinions | The scaling assumption |
| Set conditions with an owner, a date and evidence | The conditions table |
| State what the board does not control | "Not required" |
| Say what the decision makes worse | The note under the revised design |
| Review early | Six weeks of work could have been saved |

### Review checklist for Spring Boot services

| Area | Question |
|---|---|
| **Purpose** | Which goal does it support, and how will we know? |
| **Boundaries** | Does each deployable unit have a reason to be separate? |
| **Data** | Who owns each entity? Is any schema shared? |
| **Dependencies** | What happens when each one fails? Does each call have a timeout? |
| **Interfaces** | Are database entities hidden from the API? Is repetition safe? |
| **Security** | Who can do what? Is any user input executed, or used to build queries? |
| **Traceability** | Can we explain a past result? |
| **Performance** | Was the complete path tested with realistic load? |
| **Operations** | Which tier? Who is called at night? Has recovery been tested? |
| **Lifecycle** | Are versions supported? What will be removed? |

### Exercise

1. Write the opposite case: three teams, different release cycles and very different loads. Which findings would change?
2. Write the dispensation the team would need if condition 4 could not be ready for the first release. Include a risk owner and a technical limit.
3. Practise saying finding F3 to the team lead in two sentences, so that they want to hear the rest.
