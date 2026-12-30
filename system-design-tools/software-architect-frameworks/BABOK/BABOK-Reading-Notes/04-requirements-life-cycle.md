# 4. Requirements Life Cycle Management

Previous: [Elicitation and Collaboration](03-elicitation-and-collaboration.md) | [Index](README.md) | Next: [Strategy Analysis](05-strategy-analysis.md)

**In one sentence:** keep requirements and designs connected, current, ordered and agreed, from the first idea until the solution is retired.

## The five tasks

| Task | Question | Main output |
|---|---|---|
| Trace Requirements | What is this connected to? | Requirements and designs (traced) |
| Maintain Requirements | Is it still correct and reusable? | Requirements and designs (maintained) |
| Prioritize Requirements | What matters most? | Requirements and designs (prioritized) |
| Assess Requirements Changes | What happens if we change it? | Requirements and designs change assessments |
| Approve Requirements | Do we agree? | Requirements and designs (approved) |

These are not steps in a fixed order. The life cycle does not end when the solution goes live, because maintained requirements are useful for the next change.

## 1. Trace

```mermaid
flowchart LR
    G["Goal<br/>50% fewer status calls"] --> S["Stakeholder requirement<br/>See claim status online"]
    S --> F["Functional requirement<br/>Show the claim state"]
    F --> D["Design<br/>Claim status API"]
    D --> T["Test<br/>Status shown after event"]
```

- Trace **backward** to find work with no reason.
- Trace **forward** to find needs with no solution or test.

BABOK names four relationships:

| Relationship | Meaning |
|---|---|
| Derive | One requirement comes from another, at a different level of detail |
| Depends | One needs another, or is easier with it |
| Satisfy | A solution element meets a requirement |
| Validate | A test or similar element shows whether the requirement is met |

**[Practice]** The cheapest trace is an identifier. Put the requirement ID in the test, and your build can report coverage:

```java
@Test
@Tag("FR-1")
void customerSeesNewStatusAfterClaimIsApproved() { /* ... */ }
```

## 2. Maintain

Keep requirements correct, and easy to find. Good candidates for reuse are regulations, business rules, quality standards and glossary terms. Write reusable requirements without naming a product.

## 3. Prioritize

BABOK suggests these factors:

| Factor | Ask |
|---|---|
| Benefit | What do we gain? |
| Penalty | What happens if we do not do it? |
| Cost | What effort does it need? |
| Risk | Might it fail? |
| Dependencies | Does something else need it first? |
| Time sensitivity | Does its value end on a date? |
| Stability | Is it likely to change? |
| Regulatory or policy compliance | Is it obligatory? |

A common tool is MoSCoW: must, should, could, won't this time. If everything is a "must", compare in pairs: "If you could have only one of these two, which?"

**Architect's note:** technical foundation work often loses benefit comparisons unless you show the dependency or penalty. Say "without this, online claims cannot start", not "we should refactor".

## 4. Assess changes

For each proposed change, consider **benefit, cost, impact, schedule** and **urgency**. Then recommend: accept, reject or postpone.

Example: *"Let customers upload video with a claim."*

| Factor | Finding |
|---|---|
| Benefit | Helps in about 5% of motor claims |
| Cost | Storage, virus scanning, privacy review |
| Impact | API limit, mobile page, retention rule |
| Schedule | Four weeks |
| Urgency | Low |
| **Recommendation** | Postpone. Photographs cover most cases. Review after three months of data |

A good traceability model makes this quick. A poor one makes it a guess.

## 5. Approve

Approval means agreement that the requirement is good enough to continue. It may be a signature, or a product owner moving a story to "ready". Record who agreed, what and when.

- Resolve conflicts **before** asking for approval.
- Silence is not approval. Ask for a clear yes.

## Common mistakes

- A traceability spreadsheet that nobody opens.
- Priorities set once, at the start.
- Accepting "small" changes with no assessment.
- Asking for approval of 90 pages.

## Check yourself

1. A feature has no link to any goal. What should you do?
2. A regulation takes effect in June. Which priority factors apply?

<details><summary>Answers</summary>

1. Ask who needs it and why. If nobody can say, remove it.
2. Regulatory compliance and time sensitivity, and probably penalty.

</details>

## Remember

- Every requirement needs a reason and a check.
- Priority is a conversation about trade-offs, repeated often.
- Assess first, then decide.
