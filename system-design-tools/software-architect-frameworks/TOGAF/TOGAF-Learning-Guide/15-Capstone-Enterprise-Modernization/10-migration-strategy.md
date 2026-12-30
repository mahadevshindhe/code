# 10. Migration Strategy

Previous: [Architecture roadmap](09-roadmap.md) | [Capstone index](README.md) | Next: [Governance model](11-governance-model.md)

**ADM phases:** E and F.

## Approach

**Evolutionary, part by part.** A complete replacement in 18 months was compared and rejected ([ADR-002](13-architecture-decision-records.md#adr-002-replace-part-by-part)).

| Rule | Reason |
|---|---|
| Change one large thing at a time | If something fails, we know why |
| Move small groups first | Errors affect few people |
| Always have a way back that keeps new data | Otherwise it is not a way back |
| No major cutover from December to February | Renewals (CON-05) |
| Switching off is planned work | Otherwise savings never appear |

## How a domain moves

```mermaid
flowchart TB
    A["1. Copy data to<br/>the new service"] --> B["2. Keep it current<br/>with events"]
    B --> C["3. Compare daily,<br/>correct differences"]
    C --> D["4. Move reads,<br/>group by group"]
    D --> E["5. Move writes,<br/>copy back to the old system"]
    E --> F["6. Remove old access<br/>and code"]
    C -->|"differences too large"| A
    E -.->|"way back, data kept"| D
```

Step 5 is the hardest. While data is copied back, the old system can take over again. When the copying ends in step 6, there is no way back.

## Strategy for each system

| System | Strategy | Order of movement |
|---|---|---|
| BrokerPortal | Refactor, replatform | 20 brokers, 150, all |
| Customer data | New system of record | By confidence of match |
| PolicyCore runtime | Java 8 to 21, server to executable application | Test, parallel comparison, one weekend in autumn |
| Product rules | Rearchitect | One home product, then others |
| Claims | Rearchitect | Home, then all products |
| Northway policies | Migrate | By product and region. Classic cars last |
| PolicyCore policies | Migrate at renewal | Each policy, on its renewal date |
| Reports | New source | Report by report, with both results compared |

## Moving policies at renewal

A Meridian policy lasts one year. Its renewal already creates a new contract, new documents and a customer contact. Moving it at that moment means that no contract changes in the middle, and the work spreads naturally over the year.

| Question | Answer |
|---|---|
| Does it break the rule about December to February? | No. That rule is about *major cutovers*. Each renewal is a small step, tested for months before. January, with the most renewals, will not be the first month |
| What if the price differs? | Both systems calculate during a trial. Differences above 1 euro are examined |
| What about a policy that is changed during the year? | It stays in the old system until renewal |
| When is it finished? | Those renewing from 15 November 2028 begin a trial. Regular movement runs from March 2029. The rest, renewing between mid-October and February, are moved in one planned step in October 2029 |

The last row is important. "At renewal" alone would need 12 months from March 2029, and would end in February 2030, after WP6 closes. The remaining group is moved early, with unchanged terms.

## Go or stop

| Check | Go | Stop and return |
|---|---|---|
| Errors for the moved group | Below 0.5% | Above 2% |
| Response time | 95% within 1 second | Above 3 seconds |
| Differences between old and new | None in amounts | Any unexplained amount |
| Support calls | Below 1.5 times normal | Above 3 times |
| Claims payments | All sent | Any missing |

Between the two columns, the release owner decides. The person is named before the day.

## Rehearsal

Each major cutover is rehearsed twice with production-sized data, including the way back. The second must finish in 70% of the available time. Real days are never as smooth as rehearsals.

## Switching off

| Step | Northway | PolicyCore and Oracle |
|---|---|---|
| Read-only | October 2029 | October 2029 |
| No use for 60 days, checked in logs | December 2029 | December 2029 |
| Archive exported and *a restore tested* | January 2030 | January 2030 |
| Accounts and connections removed | March 2030 | March 2030 |
| Contracts ended, hardware removed | By 1 April 2030 | By 1 April 2030 |

Claims records must remain readable for ten years after closure. The archive therefore uses an open format. In 2040, nobody will have a licence for the old application.

## Main migration risks

| Risk | Early sign | Response |
|---|---|---|
| Old and new data drift apart | Daily difference count rises | Stop moving new groups |
| A forgotten user of the old database | Unknown account in logs | Remove accounts early, one at a time |
| An expert leaves | | Pairs for each area, tests that record behaviour |
| The final 10% never ends | Dates for WP7 move | Protected budget, report to the sponsor each month |
