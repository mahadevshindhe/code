# 5. Strategy Analysis

Previous: [Requirements Life Cycle](04-requirements-life-cycle.md) | [Index](README.md) | Next: [Requirements Analysis and Design Definition](06-requirements-analysis-and-design.md)

**In one sentence:** understand the real need, describe where you want to be, look at the risks, and choose how to get there.

This knowledge area is the closest to enterprise architecture, so study it well if you want to move in that direction.

## The four tasks

| Task | Question | Main output |
|---|---|---|
| Analyze Current State | Where are we, and why change? | Current State Description, Business Requirements |
| Define Future State | Where do we want to be? | Business Objectives, Future State Description, Potential Value |
| Assess Risks | What could go wrong? | Risk Analysis Results |
| Define Change Strategy | How do we get there? | Change Strategy, Solution Scope |

```mermaid
flowchart LR
    C["Current state<br/>and need"] --> G{"Gap"}
    F["Future state<br/>and objectives"] --> G
    G --> S["Change strategy<br/>and solution scope"]
    R["Risks"] --> S
```

## 1. Analyze the current state

Study only as much as you need to understand the need and plan the change.

| Look at | Meridian example |
|---|---|
| Business need | Claim calls grow by 12% each year |
| Structure and culture | Claims and Policy report to different directors |
| Capabilities and processes | Claim intake by telephone only |
| Technology | ClaimsDesk reads PolicyCore tables directly |
| Policies | Claims must be acknowledged in writing |
| Business architecture | Two units have their own claim process |
| Internal assets | Experienced handlers, ten years of claim data |
| External influences | Competitors offer online claims, new regulation |

A need can come from the top (strategy), the bottom (a daily problem), the middle (management information) or outside (customers, regulators).

### Find the cause, not the symptom

Ask "why?" until the answer is something you can change:

1. Why do calls increase? Customers ask about claim status.
2. Why do they ask? They receive no news for days.
3. Why not? Status is visible only inside ClaimsDesk.
4. Why? No interface or process shares it.

The cause is missing communication, and not the number of call-centre staff.

## 2. Define the future state

**A goal** is broad: "Make claims easy." **An objective** is measurable. Use SMART: specific, measurable, achievable, relevant, time-bounded.

> Reduce claim status calls from 10,000 to 5,000 a month within 12 months of launch.

Also describe the changed processes, skills, technology and **constraints**, such as budget, law and dates. Then state the **potential value**: benefit less cost, compared with doing nothing.

## 3. Assess risks

Write each risk as **cause, event and effect**:

> Because ClaimsDesk uses a shared database, a schema change may stop claim processing, which delays payments.

| Response | Example |
|---|---|
| Avoid | Do not change the shared schema in release 1 |
| Reduce | Add automated tests around current behaviour |
| Transfer | Insurance, or a contract with the supplier |
| Accept | Record it, name an owner, and watch it |

Learn the sponsor's attitude to risk. BABOK describes risk tolerance as **risk-averse, neutral** or **risk-seeking**.

## 4. Define the change strategy

Compare several ways to change, always including **do nothing**.

| Option | Value | Cost and risk |
|---|---|---|
| Do nothing | None | Calls continue to grow |
| Hire more call staff | Quick | Permanent cost, cause remains |
| **Status page and notifications first, then online claims** | Early value, small steps | Two systems for a time |
| Replace all claims software | High, but late | High risk, two years |

BABOK's points to consider include **enterprise readiness** (can people absorb this change?), **transition states** (useful steps on the way) and **opportunity cost** (what we cannot do because we did this).

**Solution scope** then says what is included and what is not. Written exclusions prevent many later arguments.

## How this fits TOGAF

**[Practice]** An approximate mapping:

| BABOK | TOGAF |
|---|---|
| Current State Description | Baseline Architecture |
| Future State Description | Target Architecture |
| Gap analysis | Gap analysis, Phases B to E |
| Transition states | Transition Architectures |
| Change Strategy | Architecture Roadmap, Phases E and F |

BABOK looks at the whole business change. TOGAF adds the structure and governance of the architecture. See [Strategy to roadmap](../../TOGAF/TOGAF-Learning-Guide/13-Enterprise-Transformation/01-strategy-to-roadmap.md).

## Useful techniques

Business capability analysis. Root cause analysis. SWOT. Business model canvas. Benchmarking and market analysis. Financial analysis. Business cases. Risk analysis. Scope modelling.

## Common mistakes

- Starting with a chosen technology, then searching for a reason.
- Documenting the current state for six months.
- Objectives with no starting value. "Reduce calls by 50%" means nothing if nobody knows today's number.
- Leaving out "do nothing".

## Check yourself

1. Is "become the most trusted insurer" a goal or an objective?
2. Which task produces the solution scope?

<details><summary>Answers</summary>

1. A goal. It has no measure or date.
2. Define Change Strategy.

</details>

## Remember

- Find the cause before choosing the cure.
- Measure today, so that you can prove improvement tomorrow.
- Deliver value in steps, each useful on its own.
