---
id: 2
type: story
title: "A customer views only their own orders"
parent: "epic-place-an-order"
covers: ["E01-REQ-07", "E01-REQ-08"]
okrs: []
invariants: []
context: ["_bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md"]
after: [1]
refined: true
hitl: false
risk: low
---

# A customer views only their own orders

## Description

A customer looks up an Order they placed and sees its state, lines and total. Nobody else's Order is visible to them.

## Requirements

- **E01-REQ-07 — View own Order:** WHEN a customer requests their own Order, the system shall return its state, lines, prices and total.
- **E01-REQ-08 — Hide others' Orders:** IF a customer requests another customer's Order, THEN the system shall answer that the Order does not exist.

## Invariants & Boundaries

- Must not change: how story 1 places an Order and holds stock.

## Verification

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
|---|---|---|---|
| E01-REQ-07 | Asha requests her Order | 200 with state, lines, prices and total | API test |
| E01-REQ-08 | Ben requests Asha's Order | 404, the same answer as an unknown Order | API test |

Verify: Asha places an Order and can view it. Ben requests the same Order and is told it does not exist.

## References

- parent — _bmad-output/initiative-order-management/tickets/epic-place-an-order/epic-place-an-order.md, section Requirements
- architecture — _bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md, section Invariants and decisions (AD-4, AD-7, AD-8)
