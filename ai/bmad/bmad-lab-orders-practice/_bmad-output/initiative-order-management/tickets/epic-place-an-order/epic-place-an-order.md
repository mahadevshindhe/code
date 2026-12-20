---
type: epic
title: "Place an order"
parent: "initiative-order-management"
covers: ["CAP-1", "CAP-2"]
okrs: ["OKR-2"]
invariants: ["INV-2", "INV-5"]
sources: ["_bmad-output/initiative-order-management/initiative-order-management.md", "_bmad-output/initiative-order-management/prd-order-management/prd-order-management.md"]
companions: ["_bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md"]
after: []
refined: true
risk: medium
---

# Place an order

## Description

A customer places an Order that holds real stock, then views its status.

## Outcome

A customer places an Order that holds real stock, then views its status.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
|---|---|---|---|---|---|---|---|
| OKR-2 | Quick order response: time to answer a place-order request, 95th percentile | None: new product | 1 s | 500 ms | 200 ms | API request metrics, weekly | S1 |

## Invariants

- **INV-2 — No overselling:** The system shall never reserve more units of a Product than the available stock.
- **INV-5 — Order history:** The system shall record the time and reason of every Order state change.

## Requirements

- **E01-REQ-01 — Place an Order:** WHEN a customer submits an Order for available Products, the system shall create the Order as Placed.
- **E01-REQ-02 — Reserve stock:** WHEN the system creates an Order, the system shall reserve the ordered units of every Product.
- **E01-REQ-03 — Keep the price:** WHEN the system creates an Order, the system shall store the current unit price of every Product on the Order.
- **E01-REQ-04 — Refuse a short Order:** IF any ordered Product has too little stock, THEN the system shall refuse the whole Order and leave stock unchanged.
- **E01-REQ-05 — Refuse an invalid Order:** IF an Order has no lines, an unknown Product, a repeated Product or a quantity below 1, THEN the system shall refuse the Order.
- **E01-REQ-06 — Record the start:** WHEN the system creates an Order, the system shall record the time and reason in the Order history.
- **E01-REQ-07 — View own Order:** WHEN a customer requests their own Order, the system shall return its state, lines, prices and total.
- **E01-REQ-08 — Hide others' Orders:** IF a customer requests another customer's Order, THEN the system shall answer that the Order does not exist.
- **E01-REQ-09 — Require a customer login:** IF a request has no valid customer login, THEN the system shall refuse the request.
- **E01-REQ-10 (OKR-2) — Measure response time:** WHEN the system answers a place-order request, the system shall record the response time.

## Story Coverage Matrix

| Story | Chunky Vertical Slice | Requirements Covered | Binding Invariants | OKRs Moved |
|---|---|---|---|---|
| **S1** | A customer places an Order that holds stock | E01-REQ-01, E01-REQ-02, E01-REQ-03, E01-REQ-04, E01-REQ-05, E01-REQ-06, E01-REQ-09, E01-REQ-10 | INV-2, INV-5 | OKR-2 |
| **S2** | A customer views only their own Orders | E01-REQ-07, E01-REQ-08 | None | None |

## Done when

- An Order for available stock is Placed and its stock is held.
- An Order for too many units is refused and stock stays unchanged (INV-2).
- Simultaneous Orders for the last unit produce exactly one Placed Order (INV-2).
- A customer sees their own Order and cannot see another customer's Order.
- Response times for place-order requests are readable and meet the OKR-2 Good band.

## Boundaries

- Non-goal: part-orders. The system refuses the whole Order when any Product is short.
- Non-goal: payment and the 15-minute expiry; owner: epic-pay-for-an-order.
- Non-goal: an API for adding Products or stock. Sample stock is loaded at setup.

## References

- parent — _bmad-output/initiative-order-management/initiative-order-management.md, section Capabilities
- prd — _bmad-output/initiative-order-management/prd-order-management/prd-order-management.md, section Epic map
- architecture — _bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md, section Invariants and decisions

## Notes

- Decision: 2026-12-20 — No separate setup story. S1 carries the project setup because it is the first to need it.
- Decision: 2026-12-20 — Three sample Products with prices and stock are loaded at setup.
- Decision: 2026-12-20 — Submitting the same Order twice creates two Orders. Once epic-pay-for-an-order is built, an unpaid duplicate expires after 15 minutes.
