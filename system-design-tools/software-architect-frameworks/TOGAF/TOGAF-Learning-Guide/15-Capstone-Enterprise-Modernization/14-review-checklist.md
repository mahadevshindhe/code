# 14. Architecture Review Checklist

Previous: [Architecture Decision Records](13-architecture-decision-records.md) | [Capstone index](README.md)

**ADM phase:** G. Use it before a step that is hard to reverse.

## How to use it

- Send it to the team at the *start* of the work, and not one week before the review.
- Ask for evidence. "Yes" is not evidence.
- Mark questions that do not apply, with a reason.
- **M** = must be satisfied. **S** = should be, or have a plan. **A** = advice.

## Business

| # | Question | Level | Evidence |
|---|---|---|---|
| 1 | Which goal does it serve, and what will change in the number? | M | Vision, measure |
| 2 | Does the business owner agree with the result and the timing? | M | Name, date |
| 3 | Which people must work differently, and are they prepared? | S | Training plan |

## Data

| # | Question | Level | Evidence |
|---|---|---|---|
| 4 | Is there one owner and one system of record for each entity? | M | Ownership table |
| 5 | Is another domain's data read only through APIs or events? | M | Access report |
| 6 | Are retention and deletion implemented, including copies? | M | Test |
| 7 | Is data location within the approved regions, with backups and logs? | M | Policy report |

## Application

| # | Question | Level | Evidence |
|---|---|---|---|
| 8 | Can the team release alone? | M | Last three releases |
| 9 | What happens when each dependency fails? | M | Failure tests |
| 10 | Can requests and events be repeated safely? | M | Test |
| 11 | Are API and event changes compatible? | M | Contract test |
| 12 | Are module rules checked in the build? | S | Pipeline |

## Technology and operations

| # | Question | Level | Evidence |
|---|---|---|---|
| 13 | Does the design match the service tier? | M | Zones, replicas, backup |
| 14 | Was the *complete* path tested at the required load? | M | Report |
| 15 | Has recovery been rehearsed within the RTO and RPO? | M for tier 1 | Rehearsal record |
| 16 | Would we notice a failure before customers call? | M | Alert test |
| 17 | Who answers at night, and with which instructions? | S | Rota, runbook |
| 18 | Do all runtimes have support for at least six months? | M | Weekly check |
| 19 | Is the cost known per business unit? | S | Cost report |

## Security

| # | Question | Level | Evidence |
|---|---|---|---|
| 20 | Is each request authorized for *this* record? | M | Refusal tests |
| 21 | Are there no stored passwords between services? | M | Scan |
| 22 | Is user input ever executed as code or a query? | M: no | Review, scan |
| 23 | Are logs free of personal data? | M | Scan |
| 24 | Are critical vulnerabilities corrected in time? | M | Report by age |

## Change and removal

| # | Question | Level | Evidence |
|---|---|---|---|
| 25 | Is there a tested way back that keeps new data? | M | Rehearsal |
| 26 | What will be switched off, by whom and when? | M | Plan, budget |
| 27 | Are important decisions recorded with their rejected options? | S | ADRs |
| 28 | Which exceptions are open, and when do they end? | M | Register |

## Worked result: WP5 before online intake for all products

| # | Result | Evidence | Action |
|---|---|---|---|
| 5 | **Departs** | One direct table read remains | EXC-007, 90 days, account expires |
| 6 | Conforms | Deletion test on 10-year-old records | |
| 9 | Conforms | Claims accepted while PolicyCore was stopped, 4 June | |
| 14 | Conforms | 200 per second, 95% within 0.7 seconds | |
| 15 | **Partly** | Recovery took 60 minutes, with no reserve | Automate the traffic change by October |
| 23 | **Departs** | Phone numbers found in two log lines | *Correct before release* |

**Overall: may be released when 23 is corrected. 5 and 15 are followed up.**

The team corrected number 23 the same afternoon. The review took 50 minutes, because the evidence had been prepared by the pipeline.

> One finding stops the release, although it is the smallest to correct. Another is the largest departure, and does not stop it, because its risk is limited and has an end. *Severity is about risk, and not about effort.*

---

**You have completed the capstone example.** Now create your own with the [Halden Parts brief](README.md#your-turn).
