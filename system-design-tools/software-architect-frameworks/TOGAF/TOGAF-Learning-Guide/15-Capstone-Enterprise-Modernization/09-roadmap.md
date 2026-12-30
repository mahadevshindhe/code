# 9. Architecture Roadmap

Previous: [Gap analysis](08-gap-analysis.md) | [Capstone index](README.md) | Next: [Migration strategy](10-migration-strategy.md)

**ADM phases:** E and F.

## Timeline

```mermaid
gantt
    title Meridian roadmap (illustrative dates)
    dateFormat YYYY-MM-DD
    axisFormat %b %Y
    section Transition 1
    WP1 Platform foundation      :wp1, 2027-04-01, 2027-08-01
    WP3 PolicyCore upgrade       :wp3, 2027-04-01, 2027-11-15
    WP2 Customer foundation      :wp2, 2027-08-01, 2028-04-01
    Transition 1                 :milestone, t1, 2028-04-01, 0d
    section Transition 2
    BW1 Legal approval process   :bw1, 2028-01-10, 2028-07-01
    WP4 Product configuration    :wp4, 2028-04-01, 2028-10-01
    WP5 Claims independence      :wp5, 2028-04-01, 2028-11-15
    Transition 2                 :milestone, t2, 2028-11-15, 0d
    section Target
    WP6 Northway and policies    :wp6, 2028-11-15, 2029-10-15
    WP7 Retirement               :wp7, 2029-10-15, 2030-04-01
    Target                       :milestone, t3, 2030-04-01, 0d
    section No major cutover
    Renewals 2027-28             :crit, f1, 2027-12-01, 2028-03-01
    Renewals 2028-29             :crit, f2, 2028-12-01, 2029-03-01
    Renewals 2029-30             :crit, f3, 2029-12-01, 2030-03-01
```

## Work packages

| ID | Result | Closes | Depends on | Cost, million € |
|---|---|---|---|---|
| WP1 | Teams release safely on the new platform. BrokerPortal is the first user | GAP-12, 13 | | 1.4 |
| WP2 | One customer record with an owner | GAP-01, 02, 14 | WP1 | 2.1 |
| WP3 | PolicyCore on a supported runtime | GAP-11 | | 1.2 |
| BW1 | Legal approval in two weeks | GAP-05 | | Business budget |
| WP4 | Products configured as data | GAP-03, 04, 10 | WP1 | 1.8 |
| WP5 | Online claims, no direct SQL | GAP-06, 07, 08, 14, 15 | WP1, WP2 | 2.0 |
| WP6 | One motor operation. Policies moved out of PolicyCore | GAP-09, 10, 14, 16 | WP2, WP4, WP5 | 3.1 |
| WP7 | Northway, PolicyCore and Oracle switched off | GAP-16 | WP6 | 0.9 |
| | | | **Subtotal** | **12.5** |
| | | | Contingency, about 15% | 1.9 |
| | | | **Total** | **14.4** |

## Transition architectures

| | Transition 1<br/>1 April 2028 | Transition 2<br/>15 November 2028 | Target<br/>1 April 2030 |
|---|---|---|---|
| **Value** | Staff see all policies in one place. Critical risk removed | Online claims. Products in weeks | One motor operation. Old costs end |
| **Temporary** | Customer changes copied to PolicyCore | Two motor platforms. PolicyCore still active | None |
| **Can we stop here?** | Yes | Yes, but double cost continues | |
| **Money used** | 4.7 | 8.5 | 12.5 |

Amounts exclude contingency.

## Decisions on the roadmap

| Date | Decision | Evidence needed |
|---|---|---|
| April 2028 | Release money for WP4 and WP5 | 99.5% correct matches, all new teams deploy without manual steps, PolicyCore on a supported runtime |
| November 2028 | Release money for WP6 | Two products launched by product managers, claims accepted during a PolicyCore outage |
| October 2029 | Begin switching off | No active policies in the old systems, archive tested |

## Business case

| Yearly effect after the target | Million € | Certainty |
|---|---|---|
| Net savings | +2.4 | High to medium |
| Earlier product income | +1.9 | Low |

Payback after the target: six years on savings alone, or 3.3 with product income. Doing nothing costs an estimated 1.0 more each year. The details are in [Value, cost and risk](../13-Enterprise-Transformation/03-value-cost-and-risk.md).

## If the budget were halved

Do WP1, WP3 and WP2, then WP5. Leave out WP4, WP6 and WP7 for now. This removes the critical risk and reaches goal G2, and it leaves two motor platforms. The cost is 1.4 + 1.2 + 2.1 + 2.0 = 6.7 million, close to half of 12.5.

> **Why:** a roadmap that works only with full funding is fragile. Preparing this answer early makes the discussion with the CFO much calmer.
