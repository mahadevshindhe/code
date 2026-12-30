# 2. Business Architecture

Previous: [Architecture Vision](01-architecture-vision.md) | [Capstone index](README.md) | Next: [Data Architecture](03-data-architecture.md)

**ADM phase:** B. Background: [Phase B note](../03-Architecture-Development-Method/Phase-B-Business-Architecture/README.md)

## Capability map

```mermaid
flowchart TB
    M["Meridian Insurance"] --> S["Sell"]
    M --> V["Serve"]
    M --> C["Settle claims"]
    S --> S1["Product Configuration<br/>IMPROVE"]
    S --> S2["Quotation"]
    S --> S3["Broker Management"]
    V --> V1["Customer Information<br/>IMPROVE"]
    V --> V2["Policy Administration<br/>CONSOLIDATE"]
    V --> V3["Premium Collection"]
    C --> C1["Claims Intake<br/>IMPROVE"]
    C --> C2["Claims Assessment"]
    C --> C3["Claims Payment"]
```

Four of nine capabilities change. Saying which *five do not* protects the programme from growing.

## Capability owners and targets

| Capability | Owner | Today | Target |
|---|---|---|---|
| Product Configuration | Head of Product | Developers change code | Product managers configure standard products |
| Customer Information | Head of Customer Service | No owner, four records | One owner, one record |
| Policy Administration | Head of Policy Operations | Two motor operations | One operation, standard and agreed-value products |
| Claims Intake | Head of Claims | Phone, typed twice | Online and phone, entered once |

## Value stream: Launch a product

```mermaid
flowchart LR
    A["Define<br/>offer"] --> B["Set rules<br/>and prices"]
    B --> C["Legal<br/>approval"]
    C --> D["Test"]
    D --> E["Release<br/>to sales"]
```

| Stage | Today | Technology target | Also needs a business change |
|---|---|---|---|
| Define offer | 3 weeks | 1 week | |
| Set rules and prices | 14 weeks | 1 week | Trained product managers |
| Legal approval | 7 weeks | 7 weeks | **Yes.** Technology cannot shorten this |
| Test | 6 weeks | 1 week | |
| Release to sales | 9 weeks | 1 week | |
| **Total** | **39 weeks** | **11 weeks** | **6 weeks needs a new approval process** |

The programme alone will reach 11 weeks. To reach six, legal approval must fall to two. This is included here as a *business* work item, owned by the Head of Product, so that nobody expects software to deliver it.

> **Why:** in the [Phase H story](../03-Architecture-Development-Method/Phase-H-Change-Management/README.md), this was discovered only after Transition 2. The capstone shows how a complete value stream would have revealed it at the start.

## Value stream: Settle a claim

| Stage | Problem today | Change |
|---|---|---|
| Report incident | Phone only, typed twice | Online intake |
| Confirm cover | Different lookups | One cover check, after the claim is received |
| Assess loss | None significant | None |
| Agree settlement | Approval by email | Approval recorded in Claims |
| Pay customer | Waits for the nightly file | Still nightly. BillingHub is out of scope |

The last row is honest: customers will not be paid faster because of this programme.

## Organization impact

| Group | Change | Support |
|---|---|---|
| Claims intake staff (6 re-enter data today) | Work on exceptions and customer help | Retraining, no planned job losses |
| Product managers | Configure and release products | Training before Transition 2 |
| Northway staff | One operation with Meridian | Take part in design. Early and direct information |
| IT teams | Own products instead of projects | Platform support |

## Business requirements

| ID | Requirement | Measure |
|---|---|---|
| REQ-014 | Customers see all their policies in one view | 100% of matched policies |
| REQ-031 | Any quote can be explained later | For seven years |
| REQ-027 | Claims records are kept | 10 years after closure |
| REQ-040 | Agreed-value terms for classic cars are preserved | All existing Northway contracts, with no worse terms |

## Gaps

| Item | Kind |
|---|---|
| Product configuration as a business skill | New |
| Owner for customer information | New |
| Second motor operation | Removed |
| Manual re-entry of claims | Removed |
| Legal approval process | Changed |
