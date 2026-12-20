---
id: 1
type: story
title: "A customer places an order that holds stock"
parent: "epic-place-an-order"
covers: ["E01-REQ-01", "E01-REQ-02", "E01-REQ-03", "E01-REQ-04", "E01-REQ-05", "E01-REQ-06", "E01-REQ-09", "E01-REQ-10"]
okrs: ["OKR-2"]
invariants: ["INV-2", "INV-5"]
context: ["_bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md"]
after: []
refined: true
hitl: false
risk: medium
---

# A customer places an order that holds stock

## Description

A logged-in customer places an Order and its stock is held, or the whole Order is refused. This story also sets up the Java project and database.

## Requirements

- **E01-REQ-01 — Place an Order:** WHEN a customer submits an Order for available Products, the system shall create the Order as Placed.
- **E01-REQ-02 — Reserve stock:** WHEN the system creates an Order, the system shall reserve the ordered units of every Product.
- **E01-REQ-03 — Keep the price:** WHEN the system creates an Order, the system shall store the current unit price of every Product on the Order.
- **E01-REQ-04 — Refuse a short Order:** IF any ordered Product has too little stock, THEN the system shall refuse the whole Order and leave stock unchanged.
- **E01-REQ-05 — Refuse an invalid Order:** IF an Order has no lines, an unknown Product, a repeated Product or a quantity below 1, THEN the system shall refuse the Order.
- **E01-REQ-06 — Record the start:** WHEN the system creates an Order, the system shall record the time and reason in the Order history.
- **E01-REQ-09 — Require a customer login:** IF a request has no valid customer login, THEN the system shall refuse the request.
- **E01-REQ-10 (OKR-2) — Measure response time:** WHEN the system answers a place-order request, the system shall record the response time.

## Invariants & Boundaries

- Binding invariants: `INV-2` (no overselling), `INV-5` (Order history)
- Must not change: nothing exists yet. Do not build payment, shipping or expiry.

## Verification

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
|---|---|---|---|
| E01-REQ-01, 02 | Order 2 units; 5 available | Order is Placed; 3 units available | API test on PostgreSQL |
| E01-REQ-03 | Change the Product price after ordering | The Order keeps its original price | Integration test |
| E01-REQ-04 | Two Products, the second one short | 409; no Order; stock of both unchanged | API test on PostgreSQL |
| E01-REQ-05 | No lines; unknown Product; repeated Product; quantity 0 | 400 each time; stock unchanged | API test |
| E01-REQ-06, INV-5 | Place an Order | One history record with time and reason | Integration test |
| E01-REQ-09 | No login; warehouse login | 401; 403 | API test |
| E01-REQ-10 | Place an Order | Response-time metric count rises by 1 | API test |
| INV-2 | 10 simultaneous Orders for the last unit | 1 Placed, 9 refused, 0 available | Concurrency test on PostgreSQL |

Verify: Order 2 of a Product with 5 units: the Order is Placed and 3 units remain. Then order 4: refused, and 3 units remain.

## References

- parent — _bmad-output/initiative-order-management/tickets/epic-place-an-order/epic-place-an-order.md, section Requirements
- architecture — _bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md, section Invariants and decisions (AD-1, AD-2, AD-3, AD-4, AD-6, AD-7, AD-8)
