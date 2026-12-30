# Worked Document Set: Meridian WP5, Claims Independence

Previous: [Key deliverables](03-key-deliverables.md) | [Module index](README.md)

These are completed examples of documents a Solution Architect would produce. They are shortened, and all names, figures and dates are fictional. Notes marked **Why** explain a choice, and would not appear in a real document.

**Contents**
1. [Architecture Definition Document](#1-architecture-definition-document)
2. [Architecture Requirements Specification](#2-architecture-requirements-specification)
3. [Architecture Decision Record](#3-architecture-decision-record)
4. [Roadmap extract](#4-roadmap-extract)
5. [Architecture Contract](#5-architecture-contract)
6. [How the documents connect](#6-how-the-documents-connect)

---

## 1. Architecture Definition Document

| | |
|---|---|
| **Work package** | WP5, Claims independence and online intake |
| **Status** | Approved, version 1.0 |
| **Owner** | Claims Solution Architect |
| **Approved by** | Architecture Board |
| **Next review** | At Transition 2 |

### 1.1 Decisions requested

1. Approve asynchronous cover checks. A claim may be received before cover is confirmed (ADR-018).
2. Approve the removal of ClaimsDesk's direct access to PolicyCore tables.
3. Accept the risk that some received claims will later prove not to be covered.

> **Why:** the board learns on the first page what it must decide.

### 1.2 Scope

| In scope | Out of scope |
|---|---|
| Online and phone claims intake | Claims payment |
| Claims data ownership | Northway claims, which move in WP6 |
| Cover check through events | Replacement of ClaimsDesk assessment screens |

### 1.3 Goals and constraints

- **Goal G2:** 80% of service requests completed online.
- **Constraint:** no major cutover from December to February.
- **Constraint:** claims records are kept for ten years.
- **Principles that apply:** *One Source for Each Fact* and *Changes Can Be Released Independently*.

### 1.4 Baseline

ClaimsDesk is a Java 8 application that shares an Oracle database with PolicyCore. It reads and changes customer and policy tables directly. Claims are reported by phone, and details are entered twice.

### 1.5 Target

```mermaid
flowchart LR
    SS["Self-service"] --> GW["API gateway"]
    AG["Claims staff"] --> CD["ClaimsDesk screens"]
    GW --> CS["Claims Service"]
    CD --> CS
    CS --> DB[("Claims database")]
    CS -->|"claim events"| ES["Event Distribution"]
    ES -->|"customer and cover events"| CS
```

| Domain | Target |
|---|---|
| **Business** | Customers report claims online at any time. Staff handle exceptions |
| **Data** | Claims owns the Claim entity. It keeps a read-only summary of customers and cover |
| **Application** | Claims Service holds the rules. ClaimsDesk screens call it |
| **Technology** | Service tier 1 on the shared platform |

### 1.6 Rationale

| Option | Result | Reason |
|---|---|---|
| Improve ClaimsDesk in place | Rejected | Keeps the shared database |
| Buy a claims package | Rejected | Assessment differentiates Meridian, and customization would be high |
| **New Claims Service with existing screens** | **Chosen** | Separates data first, and spreads user change over time |

### 1.7 Gaps

| Gap | Type | Action |
|---|---|---|
| Online intake | New | Build |
| Direct table access | Removed | Replace with events, then revoke access |
| Cover history | New | Policy team must publish historical cover dates |
| Double entry | Removed | Retrain intake staff |

> **Why:** the cover history row depends on another team. Meridian's original documents left it out, which caused the late surprise described in [Phase G](../03-Architecture-Development-Method/Phase-G-Implementation-Governance/README.md). This set shows the corrected version, written as it should have been from the start.

### 1.8 Risks

| Risk | Response | Owner |
|---|---|---|
| Uncovered claims are accepted, then rejected | Clear message: "received, not yet confirmed" | Head of Claims |
| Cover data is late or missing | Claim goes to manual review | Claims Operations |
| Old records cannot be matched to customers | Trial migration in the first month | Data Steward |

---

## 2. Architecture Requirements Specification

### 2.1 Requirements

| ID | Requirement | Measure | How verified |
|---|---|---|---|
| REQ-014 | Customers see all their policies in one view | 100% of matched policies | Acceptance test |
| REQ-021 | Online claim submission is available | 99.9% each month, at the gateway | Service level dashboard |
| REQ-022 | Submission is quick | 95% within 1 second, at 200 requests per second | Load test |
| REQ-023 | Submission works when PolicyCore is down | Claim is accepted | Failure test |
| REQ-024 | Cover changes reach Claims | 99% within 60 seconds | Event delay metric |
| REQ-025 | A repeated submission creates only one claim | No duplicates for the same request identifier | Automated test |
| REQ-026 | Service recovers after a regional failure | RTO 1 hour, RPO 5 minutes | Recovery rehearsal |
| REQ-027 | Claims records are retained | 10 years after closure | Retention test and audit |

### 2.2 Constraints

| ID | Constraint | Source |
|---|---|---|
| CON-03 | Customer data stays in approved regions | Compliance |
| CON-05 | No major cutover from December to February | Business |

### 2.3 Assumptions

| ID | Assumption | Checked by | Due |
|---|---|---|---|
| ASM-07 | Storm demand is at most ten times the normal rate | Claims Operations, from history | Month 1 |
| ASM-08 | The Policy team can publish historical cover dates | Policy Solution Architect | Month 2 |

> **Why:** an assumption without a person and a date is only a hope.

---

## 3. Architecture Decision Record

**ADR-018: Check cover after a claim is received**

| | |
|---|---|
| **Status** | Accepted |
| **Date** | 2028-04-20 |
| **Decided by** | Architecture Board, on the advice of the Head of Claims |

**Context.** Registering a claim requires a cover check. PolicyCore, which holds most cover data, is unavailable during nightly processing and occasionally under load. Customers often report accidents in the evening.

**Options**

| Option | Benefit | Cost |
|---|---|---|
| A. Check during submission | Immediate answer | Claims fail whenever Policy fails |
| B. Check a local copy | Fast and independent | A recent change may be missing |
| **C. Accept first, check afterwards** | Always available | Some claims are rejected later |

**Decision.** Option C. The check then uses events from Policy.

**Consequences**

- Claim submission no longer depends on PolicyCore.
- Customer messages must not suggest that cover is confirmed.
- Claims without a result within 15 minutes go to manual review.
- Staff need a new work queue.

**Revisit if** more than 5% of received claims are later rejected for lack of cover.

> **Why:** the last line tells future architects when this decision stops being right.

---

## 4. Roadmap extract

| Step | Result | Depends on | Window |
|---|---|---|---|
| 5.1 | Claims Service receives a copy of claims data | WP1, WP2 | April to June 2028 |
| 5.2 | Online intake for home insurance | 5.1 | July 2028 |
| 5.3 | Online intake for all products | 5.2, cover history from Policy | September 2028 |
| 5.4 | ClaimsDesk screens use Claims Service | 5.1 | October 2028 |
| 5.5 | Direct database access removed | 5.3, 5.4 | By 15 November 2028 |

**Transition 2 is reached** when step 5.5 is complete and WP4 is delivered.

> **Why:** step 5.5 appears as its own line. Removal is work, and it is the step most easily forgotten.

---

## 5. Architecture Contract

**Between** the Claims delivery team and the Architecture Board.

### 5.1 What the delivery team commits to

| Subject | Commitment |
|---|---|
| Data | Reads customer and policy data only through APIs or events |
| Requirements | Meets REQ-021 to REQ-027 |
| Technology | Uses the shared platform and approved frameworks |
| Evidence | Automated boundary tests, load test, failure test, database access report |
| Openness | Reports a likely departure within five working days of finding it |

### 5.2 What the architecture team commits to

| Subject | Commitment |
|---|---|
| Questions | Answered within two working days |
| Exceptions | Decided within one week |
| Dependencies | Confirms the date for cover history from the Policy team by the end of month 2 |
| Stability | No new requirements without an impact assessment |

### 5.3 Freedom

The team decides the internal design, module structure, test approach and release schedule within the agreed window.

### 5.4 Checkpoints

| When | Purpose |
|---|---|
| Month 1 | Early design conversation, trial migration result |
| Before step 5.2 | Compliance review with evidence |
| After step 5.5 | Post-implementation review |

### 5.5 If something must change

Either side may raise a Change Request. A temporary departure needs a dispensation with an owner, an end date and a technical control.

> **Why:** the freedom section is as important as the commitments. It shows the team which decisions need no permission.

---

## 6. How the documents connect

Follow one thread through the set:

| Step | Where | Content |
|---|---|---|
| Goal | ADD 1.3 | G2, customers serve themselves online |
| Decision | ADR-018 | Accept first, check afterwards |
| Requirement | ARS, REQ-023 | Works when PolicyCore is down |
| Commitment | Contract 5.1 | Failure test supplied as evidence |
| Check | Compliance review | Test result examined before step 5.2 |

If you can follow a thread like this for every important decision, the documents are doing their job.

## Exercise

1. Choose another requirement, such as REQ-027, and trace it through all five documents. Where is the thread weakest?
2. Write the compliance assessment for step 5.2, assuming that the load test reached only 150 requests per second.
3. Write WP4's Architecture Contract, including the commitments of *both* sides.

**Hint for step 1:** retention appears in the constraints and requirements, but the roadmap has no step for migrating old records. Is that a gap?
