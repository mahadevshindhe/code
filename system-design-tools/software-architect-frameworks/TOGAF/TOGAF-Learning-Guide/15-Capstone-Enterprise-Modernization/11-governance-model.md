# 11. Architecture Governance Model

Previous: [Migration strategy](10-migration-strategy.md) | [Capstone index](README.md) | Next: [Architecture Definition Document](12-architecture-definition-document.md)

**ADM phases:** Preliminary, G and H. Background: [Module 6](../07-Architecture-Governance/README.md)

## Who decides what

```mermaid
flowchart TB
    SP["Sponsor group: CIO, COO, CFO<br/>money, goals, accepted risk"] --> AB["Architecture Board<br/>shared and hard-to-reverse decisions"]
    AB --> DA["Domain architects<br/>decisions inside a domain"]
    DA --> TE["Delivery teams<br/>local and reversible decisions"]
    TE -->|"question or conflict"| DA
    DA -->|"conflict or exception"| AB
    AB -->|"business risk"| SP
```

| Decision | Team | Domain architect | Board | Sponsors |
|---|---|---|---|---|
| Internal design, approved libraries | **Decides** | Advises | | |
| Contract between two domains | Proposes | **Decides**, together | Informed | |
| New technology | Proposes | Advises | **Decides** | |
| Exception to a standard | Requests | Advises | **Decides** | Informed if risk is high |
| Change of target or transition | | Proposes | Recommends | **Decides** |
| Release of money | | | Provides evidence | **Decides** |

## Architecture Board

Six people, half from the business. It meets every two weeks for one hour, with three items at most. The chair is the COO's delegate. Urgent matters: two members, within two working days. The full charter is in [Module 6](../07-Architecture-Governance/01-governance-and-architecture-board.md#meridians-board-charter).

## Checks by moment

| Moment | Check | By |
|---|---|---|
| First week of a work package | Conversation about goal, boundaries and risks | Domain architect |
| Start | Architecture Contract | Team and board |
| Every change | Module rules, contracts, scans, policy | Pipeline |
| Before a step that is hard to reverse | Compliance review with evidence | Board or domain architect |
| After release | Results and lessons | Team and architect |
| Each transition | Goal measures, funding decision | Sponsors |

## Standards for this programme

| ID | Standard | Check |
|---|---|---|
| STD-003 | No direct reads of another domain's data | Build rule, database access report |
| STD-007 | Each remote call has a timeout | Build test |
| STD-009 | Event consumers accept repeated and late messages | Contract test |
| STD-011 | Database changes work with the previous version | Pipeline runs old tests on the new schema |
| STD-014 | Constructor injection | ArchUnit |
| STD-018 | No personal data in logs | Scan and filter |
| STD-020 | Runtime has at least six months of support | Weekly report |

## Exceptions

Each has an owner, a reason, a risk, limits and an end. Where possible, a technical control ends it. The example is [EXC-007](../07-Architecture-Governance/03-decisions-exceptions-technical-debt.md).

## Change

| Size | Example | Response |
|---|---|---|
| Small | Retire a report server | Normal change |
| Medium | Text messages for claims | ADR, update the affected part |
| Large | Usage-based insurance | New ADM cycle |

**Signals that should start a review of the target:**

- more than 5% of received claims have no cover (ADR-018)
- a change of law on data location or AI
- the number of teams doubles
- the end of support for a standard is announced
- a goal measure is off by more than 20% for two quarters

## Is governance working?

| Measure | Target | Protection against gaming |
|---|---|---|
| Days from question to decision | 10 or fewer | Share of decisions reversed later |
| Exceptions closed on time | 90% | Yearly search for unreported ones |
| Critical systems without support | 0 | |
| Teams that say advice was useful | 80% | Anonymous |
