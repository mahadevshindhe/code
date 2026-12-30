# 2. Business Analysis Planning and Monitoring

Previous: [Fundamentals](01-fundamentals.md) | [Index](README.md) | Next: [Elicitation and Collaboration](03-elicitation-and-collaboration.md)

**In one sentence:** decide how the analysis will be done, who takes part, who decides, and where the information lives.

## The five tasks

| Task | What you decide | Main output |
|---|---|---|
| Plan Business Analysis Approach | How formal, how detailed, and when | Business Analysis Approach |
| Plan Stakeholder Engagement | Who is involved, and how | Stakeholder Engagement Approach |
| Plan Business Analysis Governance | Who decides, and how changes are controlled | Governance Approach |
| Plan Business Analysis Information Management | Where information is stored, traced and reused | Information Management Approach |
| Identify Business Analysis Performance Improvements | How well the analysis is working | Business Analysis Performance Assessment |

## 1. Plan the approach

The main choice is between a predictive and an adaptive approach. Most real work is a mixture.

| | Predictive | Adaptive |
|---|---|---|
| Aim | Reduce uncertainty before work starts | Learn from early delivery |
| Requirements | Detailed at the start | Detailed just before use |
| Documents | More formal | Often a backlog and conversations |
| Approval | At planned points | Continuously, by the product owner |
| Suits | Regulation, fixed contracts, high cost of error | Unclear needs, cheap change |

**Choose for each part, not for the whole programme.** At Meridian, the regulatory reports use a predictive approach, because the rules are fixed. The customer claim form uses an adaptive approach, because nobody knows yet what customers find easy.

More complexity and risk call for more formality.

## 2. Plan stakeholder engagement

1. **List** everyone who affects the change or is affected by it.
2. **Analyse** each one: attitude, influence, decision rights and concerns.
3. **Plan** how to work with them: method, frequency and level of detail.

| | Low interest | High interest |
|---|---|---|
| **High influence** | Keep satisfied | Work with closely |
| **Low influence** | Monitor | Keep informed |

**[Practice]** Operational support, security, data protection and internal audit are often found too late.

Take care with written opinions about people. Record the *concern* ("worried about workload during storms"), not a judgement ("resistant").

## 3. Plan governance

Answer these before the first disagreement:

- Who approves requirements and designs?
- How does somebody ask for a change?
- Who assesses the impact, and who decides?
- How is priority set?
- What happens when people cannot agree?

| Decision at Meridian | Who decides |
|---|---|
| Change inside the agreed scope | Product owner |
| Change that affects another team's API | Both product owners, with the architect |
| Change to cost, date or business goal | Sponsor |
| Exception to an architecture standard | [Architecture Board](../../TOGAF/TOGAF-Learning-Guide/07-Architecture-Governance/01-governance-and-architecture-board.md) |

## 4. Plan information management

| Question | Example answer |
|---|---|
| Where is it kept? | Stories in Jira, models and decisions in Git beside the code |
| How detailed is it? | Enough for the next decision |
| What is traced? | Business goal → requirement → test |
| What is reused? | Regulation, business rules, glossary, API standards |
| Who may see it? | Claim examples contain no real personal data |

Trace only what someone will use. Full traceability is usually worth its cost in regulated work, and less often elsewhere.

## 5. Improve performance

Measure the *analysis work*, not the person.

| Sign | Possible cause |
|---|---|
| Many defects that began as unclear requirements | Weak verification, or testers involved late |
| Stories return from development with questions | Too little detail, or no examples |
| Approvals take weeks | Wrong approver, or too much in one batch |
| Built features are not used | The need was never validated |

## Useful techniques

Stakeholder list, map or personas. Brainstorming. Estimation. Lessons learned. Interviews. Workshops. Functional decomposition. Item tracking. Metrics and KPIs.

## Architect's view

**[Practice]** Ask for these three things in the plan:

1. A date for non-functional requirements **before** structural decisions are made.
2. Your name on the impact assessment for changes.
3. A named operations person from the first week.

## Common mistakes

- Copying the last project's plan.
- One level of formality for everything.
- A stakeholder map that is never updated.
- No agreed way to say no.

## Check yourself

1. A project has unclear needs and cheap releases. Which approach suits it?
2. Which task decides who approves requirements?

<details><summary>Answers</summary>

1. Adaptive.
2. Plan Business Analysis Governance. The approval itself happens later, in *Approve Requirements*.

</details>

## Remember

- Plan the work of analysis, not only the project.
- Match formality to risk.
- Agree on who decides before you need a decision.
