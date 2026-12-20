---
type: initiative
title: "Order Management"
okrs: [OKR-1, OKR-2, OKR-3]
sources: ["_bmad-output/initiative-order-management/prd-order-management/prd-order-management.md"]
companions: ["_bmad-output/initiative-order-management/prd-order-management/prd-order-management.md", "_bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md"]
after: []
risk: medium
---

# Order Management

## Description

A customer's order becomes a paid, shipped parcel, and stock, payment and order records always agree.

## Outcome

Customers order and pay for stock that really exists, and every Order ends Shipped or Cancelled with a recorded reason.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Children |
|---|---|---|---|---|---|---|---|
| OKR-1 | Fast stock release: failed payment to stock released, 95th percentile | None: new product | 60 s | 5 s | 1 s | Order history timestamps, weekly | E02 |
| OKR-2 | Quick order response: time to answer a place-order request, 95th percentile | None: new product | 1 s | 500 ms | 200 ms | API request metrics, weekly | E01 |
| OKR-3 | Few stuck orders: Paid Orders not shipped within 2 days | None: new product | 5% | 1% | 0.1% | Daily count from order records | E03 |

## Capabilities

| ID | Capability / Workstream | Owning Children | OKRs Moved |
|---|---|---|---|
| CAP-1 | Place and view an Order | E01 | OKR-2 |
| CAP-2 | Reserve stock | E01 | OKR-2 |
| CAP-3 | Release stock | E02 | OKR-1 |
| CAP-4 | Collect payment | E02 | OKR-1 |
| CAP-5 | Ship a paid Order | E03 | OKR-3 |

## Invariants

- **INV-1 — Failed payment releases stock:** IF payment for an Order fails, THEN the system shall cancel the Order and release its Reservation.
- **INV-2 — No overselling:** The system shall never reserve more units of a Product than the available stock.
- **INV-3 — Pay before shipping:** The system shall never ship an Order that is not paid.
- **INV-4 — Charge once:** The system shall never charge a customer more than once for the same Order.
- **INV-5 — Order history:** The system shall record the time and reason of every Order state change.

## Done when

- One Order goes from Placed to Paid to Shipped through the API.
- A failed payment leaves the Order Cancelled (INV-1) and releases stock within the OKR-1 Good band.
- Simultaneous Orders for the last unit produce one Placed Order and no overselling (INV-2).
- Place-order responses meet the OKR-2 Good band.
- The daily stuck-order count for OKR-3 is available.

## Boundaries

- Non-goal: user interface, product catalog management, shopping cart, stored card numbers.
- Later: refunds, returns and customer-requested cancellation.
- Touch point: payment provider, simulated; owner: epic-pay-for-an-order.

## References

- prd — _bmad-output/initiative-order-management/prd-order-management/prd-order-management.md, section Epic map
- architecture — _bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md, section Invariants and decisions

## Notes

- Decision: 2026-12-20 — The epic split comes unchanged from the PRD epic map.
