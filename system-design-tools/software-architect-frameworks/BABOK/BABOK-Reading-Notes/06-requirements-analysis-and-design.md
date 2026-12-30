# 6. Requirements Analysis and Design Definition

Previous: [Strategy Analysis](05-strategy-analysis.md) | [Index](README.md) | Next: [Solution Evaluation](07-solution-evaluation.md)

**In one sentence:** turn what you learned into clear requirements, check them, define options, and recommend the best one.

This area has the largest share of CBAP exam questions (30%).

## The six tasks

| Task | Question | Main output |
|---|---|---|
| Specify and Model Requirements | What exactly is needed? | Requirements (specified and modelled) |
| Verify Requirements | Is it written well? | Requirements (verified) |
| Validate Requirements | Does it give the right value? | Requirements (validated) |
| Define Requirements Architecture | Do they fit together as a whole? | Requirements Architecture |
| Define Design Options | How could we do it? | Design Options |
| Analyze Potential Value and Recommend Solution | Which option is best? | Solution Recommendation |

```mermaid
flowchart LR
    S["Specify<br/>and model"] --> V["Verify<br/>quality"]
    S --> W["Validate<br/>value"]
    S --> A["Requirements<br/>architecture"]
    V --> O["Design<br/>options"]
    W --> O
    A --> O
    O --> R["Recommend"]
```

## 1. Specify and model

Choose a model for the question you have:

| Question | Model |
|---|---|
| Who does it? | Organizational model, roles and permissions matrix, personas |
| Why? | Decision model, business model canvas, root cause analysis |
| What happens, in which order? | Process model, use case, user story, sequence diagram |
| What can it do? | Capability model, functional decomposition, prototype |
| What information and rules? | Data model, glossary, state model, business rules |

A model that nobody discusses is decoration. Draw it, show it, change it.

### Write testable requirements

| Weak | Better |
|---|---|
| The system must be fast | 95% of claim submissions are confirmed within 3 seconds, at 50 submissions a minute |
| The system must be secure | Only the policyholder and assigned handlers can read a claim |
| Support large files | Accept up to ten images of up to 10 MB each. Reject others with a clear message |
| Always available | Claim reporting is available 99.9% of each month, including planned work |

### User story with acceptance criteria

> As a policyholder, I want to see the state of my claim, so that I do not need to call.
>
> **Given** my claim was approved, **when** I open the claim page, **then** I see "Approved" and the expected payment date.
>
> **Given** a claim belongs to another customer, **when** I request it, **then** I receive "not found".

The second criterion is the one people forget. Write what must *not* happen.

## 2. Verify and validate

People often mix these up, so learn the difference well.

| | Verify | Validate |
|---|---|---|
| Question | Is it **written right**? | Is it the **right thing**? |
| Checks | Clear, complete, consistent, testable | Supports a business goal and gives value |
| Against | Quality standards | Business objectives and stakeholder needs |

A requirement can be perfectly written and completely useless. It passes verification and fails validation.

BABOK's quality characteristics: **atomic, complete, consistent, concise, feasible, unambiguous, testable, prioritized, understandable**.

## 3. Requirements architecture

This is **not** software architecture. It is the structure of the *requirements*: how the process, data, rules and user views fit together, with no holes and no contradictions.

Test it with one simple question: does everything named in one model exist in the others? If the process says "send to fraud review", there should be a role that reviews, a state for it, and a rule that triggers it.

## 4. Define design options

BABOK names three basic approaches: **create** (build), **purchase** (buy), or a **combination**.

| Option for Meridian | Approach |
|---|---|
| A. Extend ClaimsDesk with web pages | Create |
| B. Buy a claims product | Purchase |
| C. New Claims Service, bought notification service | Combination |

Offer real choices. Two weak options beside your favourite is not analysis.

## 5. Recommend a solution

| Criterion | Weight | A | B | C |
|---|---:|---:|---:|---:|
| Meets the objective | 40 | 3 | 4 | 4 |
| Time to first value | 25 | 4 | 2 | 4 |
| Risk to current service | 20 | 2 | 3 | 4 |
| Five-year cost | 15 | 4 | 2 | 3 |
| **Weighted score** | 100 | **3.20** | **3.00** | **3.85** |

Scores are from 1 (poor) to 5 (good). Then test the result: if a small change in weights changes the winner, say so. Recommending **no action** is also valid when no option gives enough value.

Give the reasons, not only the number. Record the choice as an [ADR](../../TOGAF/TOGAF-Learning-Guide/17-Templates-and-Checklists/architecture-decision-record.md).

## Architect's view: rules belong in one place

**[Practice]** A state model from analysis can go directly into Java, so that illegal changes are rejected in one place:

```java
enum ClaimState {
    REPORTED, UNDER_REVIEW, APPROVED, DECLINED, PAID;

    boolean canMoveTo(ClaimState next) {
        return switch (this) {
            case REPORTED -> next == UNDER_REVIEW;
            case UNDER_REVIEW -> next == APPROVED || next == DECLINED;
            case APPROVED -> next == PAID;
            case DECLINED, PAID -> false;
        };
    }
}
```

Reading this with a claims expert raises a real question: can a declined claim be reopened after a complaint? The model says no. If that is wrong, you found it in a conversation, not in production.

## Common mistakes

- "The system shall support..." with no measure.
- Verifying carefully and never validating.
- Only one option.
- Choosing scores after choosing the winner.

## Check yourself

1. A requirement is clear and testable, but supports no goal. Which check does it fail?
2. "Responses must be quick." Which quality characteristics are missing?
3. Is requirements architecture the same as application architecture?

<details><summary>Answers</summary>

1. Validation.
2. Unambiguous and testable, at least.
3. No. It is the structure of the requirements.

</details>

## Remember

- Verify = written right. Validate = right thing.
- If you cannot test it, it is not finished.
- Compare real options, and show why one wins.
