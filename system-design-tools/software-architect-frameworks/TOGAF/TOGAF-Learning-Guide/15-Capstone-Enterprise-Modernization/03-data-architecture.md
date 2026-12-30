# 3. Data Architecture

Previous: [Business Architecture](02-business-architecture.md) | [Capstone index](README.md) | Next: [Application Architecture](04-application-architecture.md)

**ADM phase:** C. Background: [Data Architecture note](../03-Architecture-Development-Method/Phase-C-Information-Systems/data-architecture.md)

## Ownership

| Entity | Business owner | System of record at the target | Others receive it by |
|---|---|---|---|
| Customer | Head of Customer Service | Customer | API, events |
| Product | Head of Product | Product | Events, local copy |
| Quote, Policy | Head of Policy Operations | Policy | API, events |
| Claim | Head of Claims | Claims | Events |
| Premium payment | Finance | BillingHub | Nightly file, through the adapter |

One rule follows: **only the system of record changes a fact.** Copies are allowed, if they are marked as copies and can be rebuilt.

## Conceptual model

```mermaid
erDiagram
    CUSTOMER ||--o{ POLICY : holds
    PRODUCT ||--|{ PRODUCT_VERSION : "is published as"
    PRODUCT_VERSION ||--o{ QUOTE : "gives rules for"
    QUOTE |o--o| POLICY : becomes
    POLICY ||--|{ COVER_PERIOD : has
    COVER_PERIOD |o--o{ CLAIM : "is checked for"
    CUSTOMER ||--o{ CLAIM : reports
```

Two details carry important requirements:

- **PRODUCT_VERSION** never changes after publication. A quote points to one version, so any price can be explained (REQ-031).
- **COVER_PERIOD** keeps history. A claim is checked against the date of the *incident*, not today. A claim may exist before its cover is confirmed (ADR-018).

## Who may do what

C = create, R = read, U = update, D = delete.

| | Customer | Product | Policy | Claim |
|---|---|---|---|---|
| **Customer** | C R U D | | | |
| **Product** | | C R U | | |
| **Policy** | R, copy | R, copy | C R U D | |
| **Claims** | R, copy | | R, copy of cover | C R U D |
| **Reporting** | R, copy | R, copy | R, copy | R, copy |

In the current state, four applications change Customer. Here, one does. Published product versions are kept, so Product has no D.

## Events

| Event | From | Main users | Order needed for |
|---|---|---|---|
| `CustomerChanged` | Customer | Policy, Claims, Reporting | Each customer |
| `ProductVersionPublished` | Product | Policy, Reporting | Each product |
| `CoverChanged` | Policy | Claims, Reporting | Each policy |
| `ClaimRegistered`, `ClaimDecided` | Claims | Reporting, Billing adapter, messages to customers | Each claim |

An example. It holds an identifier for finding repeats and a version for refusing old data:

```json
{
  "eventId": "8a5e0f5c-3f0e-4a51-9a53-5b1c1f0f7d21",
  "type": "CoverChanged",
  "occurredAt": "2028-06-14T09:12:44Z",
  "policyNumber": "POL-204518",
  "version": 7,
  "coverPeriods": [
    { "from": "2027-07-01", "to": "2028-06-30", "product": "MOTOR-STD" },
    { "from": "2028-07-01", "to": "2029-06-30", "product": "MOTOR-STD" }
  ]
}
```

There is no name or address in it. Claims does not need them for a cover check.

## Quality and matching

| Confidence of a match | Action |
|---|---|
| High | Join automatically. Keep the source of each record |
| Uncertain | A person decides |
| Low | Keep separate |

Funding checkpoint: at least 99.5% of joined records are correct, by sample. Joining two different people is much worse than showing one person twice.

## Lifecycle

| Data | Keep | Then |
|---|---|---|
| Claims | 10 years after closure (REQ-027) | Delete, with proof |
| Quotes without a policy | 7 years, for explanation (REQ-031). Personal details removed as soon as Legal allows | Delete |
| Scanned identity documents | Only as long as the law allows | Delete automatically |
| Reporting copies | Follow the source | Delete with the source |

The last row is easily forgotten. Deleting a claim while its copy remains in reporting is not deleting it.

## Classification

| Class | Examples | Protection |
|---|---|---|
| Restricted | Medical details in injury claims | Named access, field encryption, access log |
| Confidential | Customer, policy, claim | Role access, private network |
| Internal | Product rules before publication | Staff |
| Public | Published product terms | None |

## Gaps

| Item | Kind |
|---|---|
| Owner and system of record for Customer | New |
| Product rules as versioned data | New |
| Cover history through API and events | New |
| Direct table access by four applications | Removed |
| Deletion rules for each entity | New |
