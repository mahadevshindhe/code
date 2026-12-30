# 11. Worked Case Study: Online Claims at Meridian

Previous: [BABOK for Architects](10-babok-for-architects.md) | [Index](README.md) | Next: [Certification](12-certification.md)

One change, from request to evaluation, using all six knowledge areas. Meridian is fictional, and every figure is invented. Read it with a project of your own beside you.

This is a teaching version. Its details differ in places from the larger [TOGAF capstone](../../TOGAF/TOGAF-Learning-Guide/15-Capstone-Enterprise-Modernization/README.md).

## 1. The request

> "Our website is old. Build a modern claims portal in microservices." *Claims Director*

This is a solution. We need the need.

## 2. Plan

| Item | Decision |
|---|---|
| Approach | Adaptive for customer pages. Predictive for data migration and regulation |
| Sponsor | Claims Director |
| Decides priority | Claims product owner |
| Decides on exceptions to standards | Architecture Board |
| Information | Stories in Jira. Models, ADRs and glossary in Git |

| Stakeholder | Concern | Engagement |
|---|---|---|
| Claims Director | Rising cost | Meeting every two weeks |
| Claims handlers | Workload, future of their jobs | Observation, two handlers in the team |
| Customers | Speed, and knowing what happens | Interviews, prototype tests |
| Data protection officer | Photographs, health information | Review before design |
| Operations | Night support | In the team from week one |
| PolicyCore team | Changes to their system | API workshop |

## 3. Elicit

| Source | Finding | State |
|---|---|---|
| Six customer interviews | "I never know what is happening" | Confirmed |
| Call records, one month: 16,000 claim calls | 10,000 ask for status. 6,000 report a new claim | Confirmed |
| Two days beside handlers | The same data is typed twice | Confirmed |
| ClaimsDesk code | Claims over €10,000 need a second approval | Rule confirmed. Limit is **out of date**, now €15,000 |
| Director | "The website is the problem" | **Not supported** by the evidence |

## 4. Strategy

**Need:** customers cannot see or start a claim without a telephone call.

**Current state:** telephone intake in office hours, status only inside ClaimsDesk, direct reads of PolicyCore tables.

| ID | Objective | Today | Target, 12 months after launch |
|---|---|---:|---:|
| O1 | Status calls a month | 10,000 | 5,000 |
| O2 | New claims reported online | 0% | 40% |
| O3 | Average time to settle | 18 days | 12 days |

**Value.** An average call costs €6.

| Item | Calculation | Each year |
|---|---|---:|
| Fewer status calls | 5,000 × €6 × 12 | €360,000 |
| Fewer intake calls (40% of 6,000) | 2,400 × €6 × 12 | €172,800 |
| Running cost | Cloud, messages, support | −€120,000 |
| **Net yearly benefit, at target** | | **€412,800** |

With an investment of €600,000, payback at full benefit takes about 17 months. The real figure is longer, because benefits grow slowly in year one. Tell the sponsor that too.

**Main risks**

| Risk | Response |
|---|---|
| Because the database is shared, a schema change may stop ClaimsDesk | Avoid: change no shared table in release 1, and use an adapter |
| Because fraud checks could appear in the status, a person under investigation may be warned | Avoid: show "Under review" for all checks |
| Because handlers fear for their jobs, they may not support the change | Reduce: involve them, and explain new roles early |

**Options for change**

| Option | Result |
|---|---|
| Do nothing | Calls keep growing |
| More call staff | Cost without a cure |
| Buy a complete claims product | Good functions, but 18 months to first value |
| **In steps: status first, then intake** | **Chosen.** Value after four months, and lower risk |

**In scope:** claim status, online reporting for home and motor, notifications.

**Out of scope:** Northway claims, automatic payment, replacing ClaimsDesk.

## 5. Requirements

| ID | Type | Requirement | From | Priority |
|---|---|---|---|---|
| BR-1 | Business | Halve claim status calls within 12 months of launch | O1 | Must |
| BR-2 | Business | Receive 40% of new claims online within 12 months of launch | O2 | Must |
| SR-1 | Stakeholder | A customer can see a claim's state at any time | BR-1 | Must |
| SR-2 | Stakeholder | A customer can report a claim at any time | BR-2 | Must |
| FR-1 | Functional | Show state, next step and expected date | SR-1 | Must |
| FR-2 | Functional | Notify the customer when the state changes | SR-1 | Must |
| FR-3 | Functional | Accept up to ten photographs of 10 MB each | SR-2 | Should |
| NFR-1 | Non-functional | Confirm 95% of submissions within 3 seconds, at 50 a minute | SR-2 | Must |
| NFR-2 | Non-functional | Accept claims when PolicyCore is unavailable | SR-2 | Must |
| NFR-3 | Non-functional | Only the policyholder and assigned handlers can read a claim | Data protection | Must |
| TR-1 | Transition | Load open claims before launch, with every record reconciled | SR-1 | Must |
| TR-2 | Transition | Train handlers two weeks before launch | Handlers | Must |

### Claim states

```mermaid
stateDiagram-v2
    [*] --> Reported
    Reported --> UnderReview
    UnderReview --> Approved
    UnderReview --> Declined
    Approved --> Paid
    Paid --> [*]
    Declined --> [*]
```

A validation workshop found a gap: a customer may **appeal** a declined claim. The team agreed to handle appeals by telephone in release 1, and wrote it down as an exclusion.

### Verify and validate

| Requirement | Verified? | Validated? | Action |
|---|---|---|---|
| "The portal must be modern" | No, not testable | No | Removed |
| Chat with a handler | Yes | No, does not support O1 to O3 | Postponed |
| NFR-2 | Yes | Yes, storms cause peaks and failures together | Kept |

## 6. Design options

| Criterion | Weight | Pages in ClaimsDesk | Claims Service beside ClaimsDesk | Several microservices |
|---|---:|---:|---:|---:|
| Meets requirements | 40 | 2 | 5 | 5 |
| Time to first value | 30 | 4 | 4 | 2 |
| Cost to run | 15 | 4 | 3 | 2 |
| Risk | 15 | 3 | 4 | 2 |
| **Weighted score** | 100 | **3.05** | **4.25** | **3.20** |

Scores are from 1 (poor) to 5 (good).

**Recommendation:** one Claims Service in Spring Boot, with its own PostgreSQL database, beside ClaimsDesk. The first option fails NFR-2, because it depends on the shared database. The third solves problems that no requirement describes.

```mermaid
flowchart LR
    CU["Customer"] --> GW["API gateway"]
    GW --> CS["Claims Service<br/>Spring Boot"]
    CS --> DB[("PostgreSQL")]
    CS --> BL[("Photographs<br/>Azure Blob Storage")]
    CS <-->|"claim events"| K["Kafka"]
    K --> NS["Notification<br/>supplier"]
    K <-->|"through an adapter"| CD["ClaimsDesk"]
    K <-->|"policy check, later"| PC["PolicyCore<br/>adapter"]
```

The claim is saved first, and the policy is checked afterwards. This one choice satisfies NFR-2. Its cost: a customer may report a claim on an expired policy, and learn about it later. The sponsor accepted this.

## 7. A change request

*"Add Northway claims to release 1."*

| Factor | Assessment |
|---|---|
| Benefit | 15% more customers |
| Cost | A second data migration and a second adapter |
| Impact | Different states, SQL Server source |
| Schedule | Ten more weeks |
| Urgency | Low. Northway customers can still call |
| **Decision** | Postponed to release 3 by the sponsor. Current customers come first |

## 8. Evaluate

Six months after launch:

| Objective | Before | Now | Target at 12 months | View |
|---|---:|---:|---:|---|
| O1: status calls a month | 10,000 | 6,200 | 5,000 | Good progress |
| O2: online claims | 0% | 18% | 40% | At risk |
| O3: days to settle | 18 | 17 | 12 | Little change |

| Finding | Kind of limitation | Action |
|---|---|---|
| Many customers stop at the policy number field | Solution | Let them search by name, birth date and postcode, with a code sent to the registered phone |
| Brokers still tell customers to call | Enterprise | Broker information campaign |
| A claim waits nine days for an assessor | Enterprise | New analysis of assessor planning |

O3 was never mainly a software problem. The new need goes back to Strategy Analysis, and the cycle starts again.

## 9. What to notice

1. The request asked for a portal in microservices. The answer was **status information, and one service**.
2. An old limit in the code was wrong. Copying it would have kept the error.
3. The most important design decision came from one non-functional requirement.
4. Nobody asked at the start whether software could achieve O3. Test each objective against its cause earlier.
5. Two of the three final actions need no code.

## Your turn

Use a project you know. Produce, in at most five pages:

- [ ] the need, with evidence from two sources
- [ ] three objectives, with today's value
- [ ] what is in and out of scope
- [ ] ten requirements, with at least one of each type
- [ ] three options, including "do nothing" or "buy"
- [ ] a recommendation with its main disadvantage
- [ ] how and when you will measure the result

Then ask a colleague to find one requirement they cannot test. Fix it.
