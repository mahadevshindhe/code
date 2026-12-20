---
type: epic
title: "Ship an order"
parent: "initiative-order-management"
covers: ["CAP-5"]
okrs: ["OKR-3"]
invariants: ["INV-3", "INV-5"]
sources: ["_bmad-output/initiative-order-management/initiative-order-management.md", "_bmad-output/initiative-order-management/prd-order-management/prd-order-management.md"]
companions: ["_bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md"]
after: []
refined: false
risk: medium
---

# Ship an order

## Description

A warehouse worker dispatches Paid Orders, and no unpaid Order ships.

## Outcome

A warehouse worker dispatches Paid Orders, and no unpaid Order ships.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
|---|---|---|---|---|---|---|---|
| OKR-3 | Few stuck orders: Paid Orders not shipped within 2 days | None: new product | 5% | 1% | 0.1% | Daily count from order records | Set when refined |

## Invariants

- **INV-3 — Pay before shipping:** The system shall never ship an Order that is not paid.
- **INV-5 — Order history:** The system shall record the time and reason of every Order state change.

## Done when

- A warehouse worker moves a Paid Order to Shipped.
- The system refuses to ship an unpaid Order (INV-3).
- The daily count of stuck Orders for OKR-3 is available.

## Boundaries

- Non-goal: courier integration and parcel tracking.

## References

- parent — _bmad-output/initiative-order-management/initiative-order-management.md, section Capabilities
- prd — _bmad-output/initiative-order-management/prd-order-management/prd-order-management.md, section Epic map
- architecture — _bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md, section Invariants and decisions

## Notes

- Waits on epic-pay-for-an-order because: shipping needs a Paid Order.
