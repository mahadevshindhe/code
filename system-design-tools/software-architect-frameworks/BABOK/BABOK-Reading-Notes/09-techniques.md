# 9. The 50 Techniques

Previous: [Competencies and Perspectives](08-competencies-and-perspectives.md) | [Index](README.md) | Next: [BABOK for Architects](10-babok-for-architects.md)

You do not need all of them. Learn ten well, and know that the others exist. The list is not exhaustive, and you may use techniques that are not in BABOK.

## Learn these ten first

**[Practice]** This choice is for solution architects.

| Technique | Why |
|---|---|
| Interviews | The start of nearly everything |
| Workshops | Agreement between groups |
| Root Cause Analysis | Avoids solving the wrong problem |
| Scope Modelling | Shows the boundary. Similar to a context diagram |
| Process Modelling | Shows where work waits |
| Data Modelling | Shared language and ownership |
| Non-Functional Requirements Analysis | Drives the architecture |
| Decision Analysis | Fair comparison of options |
| Prioritization | You cannot do everything |
| Metrics and KPIs | Proves value |

## All 50, grouped by use

The numbers follow BABOK chapter 10. The grouping is ours.

### Learn from people and sources

| # | Technique | Use it to |
|---|---|---|
| 5 | Brainstorming | Produce many ideas quickly |
| 10 | Collaborative Games | Help groups think together |
| 14 | Data Mining | Find patterns in data |
| 18 | Document Analysis | Learn from existing documents |
| 21 | Focus Groups | Hear reactions from a selected group |
| 25 | Interviews | Learn from one person or a few in depth |
| 31 | Observation | See how work is really done |
| 45 | Survey or Questionnaire | Ask many people the same questions |
| 50 | Workshops | Reach shared results in a short time |

### Understand the business

| # | Technique | Use it to |
|---|---|---|
| 3 | Balanced Scorecard | View performance from finance, customer, process, and learning and growth |
| 4 | Benchmarking and Market Analysis | Compare with others |
| 6 | Business Capability Analysis | See what the business can do, and how well |
| 8 | Business Model Canvas | Show how the business creates value on one page |
| 32 | Organizational Modelling | Show units, roles and reporting |
| 40 | Root Cause Analysis | Find the cause behind a symptom |
| 43 | Stakeholder List, Map, or Personas | Know who is involved |
| 46 | SWOT Analysis | List strengths, weaknesses, opportunities, threats |

### Model process and behaviour

| # | Technique | Use it to |
|---|---|---|
| 13 | Data Flow Diagrams | Show how data moves |
| 22 | Functional Decomposition | Divide something large into parts |
| 34 | Process Analysis | Find waste and delay |
| 35 | Process Modelling | Show steps, roles and decisions |
| 41 | Scope Modelling | Show what is inside and outside |
| 42 | Sequence Diagrams | Show messages in order |
| 44 | State Modelling | Show the states of an item, and allowed changes |
| 47 | Use Cases and Scenarios | Describe interaction toward a goal, with exceptions |

### Model information and rules

| # | Technique | Use it to |
|---|---|---|
| 9 | Business Rules Analysis | Find and state rules separately from process |
| 11 | Concept Modelling | Agree on business terms and how they relate |
| 12 | Data Dictionary | Define data elements exactly |
| 15 | Data Modelling | Show entities, attributes and relationships |
| 17 | Decision Modelling | Show how a repeated decision is made |
| 23 | Glossary | Define shared terms |
| 24 | Interface Analysis | Understand connections between people and systems |
| 39 | Roles and Permissions Matrix | Show who may do what |

### Define and check requirements

| # | Technique | Use it to |
|---|---|---|
| 1 | Acceptance and Evaluation Criteria | Say what is acceptable, and compare options |
| 2 | Backlog Management | Keep remaining work ordered |
| 30 | Non-Functional Requirements Analysis | State how well a system must work |
| 33 | Prioritization | Decide what comes first |
| 36 | Prototyping | Learn from an early example |
| 37 | Reviews | Find errors in a work product |
| 48 | User Stories | State a small need, with its reason |

### Decide, plan and measure

| # | Technique | Use it to |
|---|---|---|
| 7 | Business Cases | Justify a change |
| 16 | Decision Analysis | Compare options under uncertainty |
| 19 | Estimation | Forecast cost and effort |
| 20 | Financial Analysis | Test financial value |
| 26 | Item Tracking | Follow issues and actions to closure |
| 27 | Lessons Learned | Improve next time |
| 28 | Metrics and Key Performance Indicators (KPIs) | Measure performance |
| 29 | Mind Mapping | Organize thoughts |
| 38 | Risk Analysis and Management | Find and treat risks |
| 49 | Vendor Assessment | Judge a supplier |

## Pairs that people confuse

| Pair | Difference |
|---|---|
| Decision **Analysis** and Decision **Modelling** | One choice with several options, against a repeated business decision such as "approve this claim?" |
| Process **Analysis** and Process **Modelling** | Finding improvements, against drawing the process |
| Concept Modelling and Data Modelling | Business words, against data structure |
| Glossary and Data Dictionary | Meaning of terms, against exact format and allowed values of data |
| Acceptance and Evaluation criteria | Minimum to pass (yes or no), against a scale for comparing options |
| Focus Group and Workshop | Collects opinions, against producing a result together |

## Four short examples

### Decision model

"Can this claim be paid automatically?" (An illustration. Automatic payment is not in the [case study](11-case-study.md) scope.)

| Policy active | Fraud flag | Amount | Result |
|---|---|---|---|
| No | Any | Any | Manual review |
| Yes | Yes | Any | Manual review |
| Yes | No | Up to €500 | Pay automatically |
| Yes | No | Over €500 | Manual review |

Every combination has exactly one answer. That is the test of a complete decision table.

### Scope model

```mermaid
flowchart LR
    C["Customer"] -->|"claim, photographs"| S(("Online claims"))
    S -->|"status"| C
    S -->|"check policy"| P["PolicyCore"]
    S <-->|"claims and status"| D["ClaimsDesk"]
    S -->|"messages"| N["Notification supplier"]
```

### Financial analysis

An investment costs €300,000 and saves €150,000 a year, for three years.

| Measure | Calculation | Result |
|---|---|---|
| Net benefit | 450,000 − 300,000 | €150,000 |
| Return on investment | 150,000 ÷ 300,000 | 50% over three years |
| Payback | 300,000 ÷ 150,000 | 2 years |
| Net present value at 8% | 150,000 × 2.5771 − 300,000 | about €86,600 |

Net present value is lower than net benefit because money received later is worth less today.

### Non-functional requirement

Use source, stimulus, response and measure:

> During a storm, when 500 customers submit claims in ten minutes, the system accepts all of them and confirms 95% within 3 seconds, even if PolicyCore is unavailable.

This one sentence points to an asynchronous design. That is why this technique matters so much to you.

## Check yourself

1. You must choose between three vendors. Which techniques help?
2. Users cannot describe their work. Which technique helps?

<details><summary>Answers</summary>

1. Vendor Assessment, Decision Analysis, and Acceptance and Evaluation Criteria.
2. Observation.

</details>

## Remember

- Start with the question, then choose the technique.
- Combine techniques: one to learn, one to model, one to check.
