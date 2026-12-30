# 3. Elicitation and Collaboration

Previous: [Planning and Monitoring](02-planning-and-monitoring.md) | [Index](README.md) | Next: [Requirements Life Cycle](04-requirements-life-cycle.md)

**In one sentence:** draw out information from people, documents and systems, confirm it, share it, and keep people working together.

BABOK says *elicitation*, meaning to draw out. Requirements are rarely ready to be collected, and people often do not know what they need until you help them see it.

## The five tasks

| Task | What you do | Main output |
|---|---|---|
| Prepare for Elicitation | Set the goal, choose the technique, arrange people and material | Elicitation Activity Plan |
| Conduct Elicitation | Run it, and record what you learn | Elicitation Results (unconfirmed) |
| Confirm Elicitation Results | Check accuracy and consistency | Elicitation Results (confirmed) |
| Communicate Business Analysis Information | Give each audience what it needs | Business Analysis Information (communicated) |
| Manage Stakeholder Collaboration | Keep commitment, and handle problems early | Stakeholder Engagement |

```mermaid
flowchart LR
    P["Prepare"] --> C["Conduct"]
    C --> F["Confirm"]
    F -->|"gap or conflict"| P
    F --> S["Communicate"]
    M["Manage collaboration<br/>(all the time)"] -.-> P
    M -.-> C
    M -.-> F
    M -.-> S
```

## Three kinds of elicitation

| Kind | How | Example |
|---|---|---|
| **Collaborative** | Direct contact with people | Interview, workshop, observation |
| **Research** | Study sources they may not know about | Documents, logs, database, competitors |
| **Experiment** | Try something to find out | Prototype, proof of concept, A/B test |

Use at least two. Interviews tell you what people *believe* happens. Data tells you what *happens*.

## Choose a technique

| Situation | Try |
|---|---|
| Sensitive topic, or one expert | Interview |
| Many people must agree | Workshop |
| People cannot explain what they do | Observation |
| Hundreds of users | Survey |
| Legacy system with no documentation | Document analysis, interface analysis, data mining |
| Users will "know it when they see it" | Prototype |

## Better questions

| Instead of | Ask |
|---|---|
| "What do you want?" | "Show me the last time you did this." |
| "Do you need it in real time?" | "What goes wrong if it is one hour late?" |
| "Is that all?" | "What happens when it fails?" |
| "Should it be fast?" | "How long do you wait today? When do you give up?" |

Close every interview with: **"Who else should I speak to?"**

## Example at Meridian

The claims director says: "Customers telephone because the website is old."

| Source | Finding |
|---|---|
| Interview, claims handler | Most callers ask "what is happening with my claim?" |
| Call records, one month | 10,000 of 16,000 claim calls ask about an existing claim |
| Observation | Handlers open three screens to answer |

The first statement would have paid for a new design. The evidence points to a missing piece of information: claim status.

## Confirm results

- Send notes within a day, while memory is fresh.
- Compare sources with each other. Differences are findings.
- Separate **fact**, **opinion** and **assumption**.

Confirming is a light check that you recorded things correctly. It is not *verification* (is the requirement well written?) or *validation* (does it give value?). See [note 6](06-requirements-analysis-and-design.md).

## Communicate

| Audience | Give them |
|---|---|
| Sponsor | One page: problem, options, cost, decision needed |
| Developers | Examples, rules, exceptions and API contracts |
| Testers | Acceptance criteria |
| Operations | Load, failure behaviour, support process |

Sending a document is not communication. Check that it was understood.

## Architect's view: elicit from the legacy system

**[Practice]** An old Java application holds requirements that nobody remembers. Look at:

- validation code and database constraints, for business rules
- scheduled jobs, for hidden processes
- access logs, for functions really in use
- other systems' database accounts, for hidden consumers

Then ask the business whether each rule is **still wanted**. Old code shows what the system does, not what it should do. A rule found in code is an *unconfirmed* result.

## Common mistakes

- Listening only to managers, and not to those who do the work.
- Asking questions that contain the answer.
- Inviting fifteen people to an interview.
- Never confirming notes.
- Showing a polished prototype too early, so people discuss colours.

## Check yourself

1. You have just finished a workshop. What is the state of your results?
2. Which kind of elicitation is a proof of concept?

<details><summary>Answers</summary>

1. Unconfirmed, until you check them with the participants and other sources.
2. Experiment.

</details>

## Remember

- Combine what people say with what data shows.
- Prepare, conduct, confirm.
- Collaboration is continuous, and not a meeting.
