---
type: epic
title: "Pay for an order"
parent: "initiative-order-management"
covers: ["CAP-3", "CAP-4"]
okrs: ["OKR-1"]
invariants: ["INV-1", "INV-4", "INV-5"]
sources: ["_bmad-output/initiative-order-management/initiative-order-management.md", "_bmad-output/initiative-order-management/prd-order-management/prd-order-management.md"]
companions: ["_bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md"]
after: []
refined: false
risk: medium
---

# Pay for an order

## Description

A customer pays for an Order, and a failed payment cancels the Order and releases its stock.

## Outcome

A customer pays for an Order, and a failed payment cancels the Order and releases its stock.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
|---|---|---|---|---|---|---|---|
| OKR-1 | Fast stock release: failed payment to stock released, 95th percentile | None: new product | 60 s | 5 s | 1 s | Order history timestamps, weekly | Set when refined |

## Invariants

- **INV-1 — Failed payment releases stock:** IF payment for an Order fails, THEN the system shall cancel the Order and release its Reservation.
- **INV-4 — Charge once:** The system shall never charge a customer more than once for the same Order.
- **INV-5 — Order history:** The system shall record the time and reason of every Order state change.

## Done when

- A successful payment moves the Order to Paid.
- A failed payment leaves the Order Cancelled and its stock available (INV-1), within the OKR-1 Good band.
- A provider timeout never produces a second charge (INV-4).
- An Order unpaid for 15 minutes is Cancelled and its stock is available.

## Boundaries

- Non-goal: refunds, and any real payment provider.

## References

- parent — _bmad-output/initiative-order-management/initiative-order-management.md, section Capabilities
- prd — _bmad-output/initiative-order-management/prd-order-management/prd-order-management.md, section Epic map
- architecture — _bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md, section Invariants and decisions

## Notes

- Decision: 2026-12-20 — An unpaid Order holds its stock for 15 minutes, then the system cancels it and releases the stock.
- Decision: 2026-12-20 — After a provider timeout the Order stays Placed, and the system checks the result before it retries or cancels.
- Waits on epic-place-an-order because: payment needs a Placed Order with a Reservation.
