# 8. Gap Analysis

Previous: [Target-state architecture](07-target-state.md) | [Capstone index](README.md) | Next: [Architecture roadmap](09-roadmap.md)

**ADM phases:** B, C and D, brought together in E. Technique: [Analysing the change](../06-Architecture-Techniques/02-analysing-the-change.md)

## Application matrix

Rows are the baseline. Columns are the target.

| Baseline ↓ / Target → | Customer | Product | Policy | Claims | Self-service | Reporting | BillingHub | **Removed** |
|---|---|---|---|---|---|---|---|---|
| **PolicyCore** | Customer data | Product rules | Policies, quotes | | | | | Runtime, 48 unused rules |
| **ClaimsDesk** | Customer edits | | | Screens, claims | | | | Direct SQL |
| **Northway Motor** | Customers | Agreed value | Motor policies | Motor claims | | | | Platform |
| **CustomerWeb** | | | | | Functions | | | Whole application |
| **ReportMart** | | | | | | Reports | | Old jobs |
| **BillingHub** | | | | | | | **Kept** | |
| **BrokerPortal** | **Kept**, with a new interface. It has no target column, because it changes no domain | | | | | | | Private API |
| **New** | Matching, review | Versions, approval | Cover history | Online intake | One view | | Adapter | |

Read the *Removed* column aloud in a workshop, and ask, "Does anyone still need this?" At Meridian, that question found the yearly regulator file, `regfile`. It was in the baseline, in no target column, and nobody had chosen to remove it.

## All gaps

| ID | Gap | Domain | Kind | Goal | Work package |
|---|---|---|---|---|---|
| GAP-01 | No owner for Customer | Business, data | New | G2 | WP2 |
| GAP-02 | Four writers of Customer | Data | Changed | G2 | WP2 |
| GAP-03 | Product rules in code | Business, data | New | G1 | WP4 |
| GAP-04 | Product managers cannot configure | Business | New skill | G1 | WP4 |
| GAP-05 | Legal approval takes seven weeks | Business | Changed | G1 | **BW1** |
| GAP-06 | Claims by phone only | Business, application | Changed | G2 | WP5 |
| GAP-07 | Direct SQL from ClaimsDesk | Application | Removed | G1, G2 | WP5 |
| GAP-08 | No cover history for others | Data | New | G2 | WP5, by the Policy team |
| GAP-09 | Two motor operations | Business | Consolidated | G3 | WP6 |
| GAP-10 | No agreed-value product in Policy | Application | New | G3 | WP4, WP6 |
| GAP-11 | Unsupported runtime | Technology | Changed | G3 | WP3 |
| GAP-12 | No events, pipeline or observability | Technology | New | All | WP1 |
| GAP-13 | Passwords in files, shared accounts | Technology | Removed | G3 | WP1, then each package |
| GAP-14 | No deletion of old data | Data | New | G3 | WP2, WP5, WP6 |
| GAP-15 | Regulator file `regfile` | Application | **Undecided, then kept** | Legal | WP5 |
| GAP-16 | PolicyCore and Oracle still running | Technology | Removed | G3 | WP6, WP7 |

**BW1** is a business work item: a new legal approval process, owned by the Head of Product. It needs almost no software. Without it, goal G1 will not be reached.

## Gaps joined into packages

```mermaid
flowchart LR
    G12["GAP-12, 13"] --> W1["WP1 Platform"]
    G1["GAP-01, 02, 14"] --> W2["WP2 Customer"]
    G11["GAP-11"] --> W3["WP3 Upgrade"]
    G3["GAP-03, 04, 10"] --> W4["WP4 Product"]
    G6["GAP-06, 07, 08,<br/>14, 15"] --> W5["WP5 Claims"]
    G9["GAP-09, 10,<br/>14, 16"] --> W6["WP6 Northway and<br/>PolicyCore policies"]
    G16["GAP-16"] --> W7["WP7 Retirement"]
    G5["GAP-05"] --> B1["BW1 Legal<br/>approval"]
```

## Quality check

| Test | Result |
|---|---|
| Every gap has a work package | Yes |
| Every work package closes at least one gap | Yes |
| Every goal has at least one gap | G1: 4, G2: 5, G3: 6, without counting GAP-12, which supports all |
| Every baseline item is kept, changed or removed *on purpose* | Yes, after `regfile` |
