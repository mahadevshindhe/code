---
title: "Order Management"
template: prd
version: 1.5.0
status: final
created: "2026-12-20"
updated: "2026-12-20"
sources: []
---

# Order Management

## Table of Contents

- [Problem and users](#problem-and-users): who needs this and why
- [OKRs](#okrs): how success is graded
- [Scope and non-goals](#scope-and-non-goals): what is in, later and never
- [Invariants](#invariants): rules no epic may break
- [Shared nouns and seams](#shared-nouns-and-seams): common words, order states, outside systems
- [Journeys](#journeys): the flow end to end
- [Capabilities Matrix](#capabilities-matrix): capability to epic map
- [Epic map](#epic-map): how the work splits
- [Deferred decisions and risks](#deferred-decisions-and-risks): open questions
- [Assumptions](#assumptions): accepted defaults nobody has tested

## Problem and users

This is a practice product for learning BMad. Its readers are the architect, the product owner and the developers who build the next steps.

An online shop must turn a customer's order into a paid, shipped parcel. When ordering, stock and payment disagree, the shop sells items it does not have or keeps stock locked for orders nobody paid for.

- **Customer:** wants to order, pay and know where the order stands.
- **Warehouse worker:** wants to see only orders that are paid and ready to ship.
- **Not served:** marketplace sellers and business buyers.

## OKRs

**Objective: every order ends in a correct, explainable state.**

| ID | Measure | Passable | Good | Excellent | How measured | Epics |
|---|---|---|---|---|---|---|
| **OKR-1** Fast stock release | Time from failed payment to stock released, 95th percentile | 60 s | 5 s | 1 s | Order history timestamps, weekly | E02 |
| **OKR-2** Quick order response | Time to answer a place-order request, 95th percentile | 1 s | 500 ms | 200 ms | API request metrics, weekly | E01 |
| **OKR-3** Few stuck orders | Paid orders not shipped within 2 days | 5% | 1% | 0.1% | Daily count from order records | E03 |

**Counter-metric:** the share of orders cancelled after payment succeeded keeps few stuck orders (OKR-3) honest.

## Scope and non-goals

- **In now:** place an order, reserve stock, pay, cancel on failed payment, ship, view an order's status.
- **Later:** refunds and returns, when customers ask for them after launch; customer-requested cancellation, when support requests justify it.
- **Never:** product catalog management, shopping cart, or storing card numbers.
- **No user interface:** this delivery is a backend API.

## Invariants

- **INV-1 — Failed payment releases stock:** IF payment for an Order fails, THEN the system shall cancel the Order and release its Reservation.
- **INV-2 — No overselling:** The system shall never reserve more units of a Product than the available stock.
- **INV-3 — Pay before shipping:** The system shall never ship an Order that is not paid.
- **INV-4 — Charge once:** The system shall never charge a customer more than once for the same Order.
- **INV-5 — Order history:** The system shall record the time and reason of every Order state change.

## Shared nouns and seams

| Noun | What it is | Major states | Record held by |
|---|---|---|---|
| **Order** | A customer's request to buy one or more Products | Placed, Paid, Shipped, Cancelled | Ordering |
| **Stock Item** | The count of units on hand for a Product | — | Inventory |
| **Reservation** | Units held for one Order | Held, Released, Used | Inventory |
| **Payment** | One attempt to collect an Order's total | Pending, Succeeded, Failed | Payment |
| **Shipment** | The parcel sent for an Order | Created, Dispatched | Shipping |

```mermaid
stateDiagram-v2
    [*] --> Placed: stock reserved
    Placed --> Paid: payment succeeded
    Placed --> Cancelled: payment failed or 15 minutes unpaid, stock released
    Paid --> Shipped: shipment dispatched
    Shipped --> [*]
    Cancelled --> [*]
```

*An Order's life. Shipped and Cancelled are final.*

**Outside systems**

| System | What crosses | Who owns the other side |
|---|---|---|
| Payment provider | Charge request; success or failure result | Provider; simulated in this practice project |

## Journeys

**UJ-1: Asha buys a keyboard.** Asha starts with a chosen product and ends with a shipped order.

```mermaid
flowchart LR
    A[Asha places the order] --> B{Enough stock?}
    B -- no --> C[Order refused]
    B -- yes --> D[Stock reserved - E01]
    D --> E{Payment succeeds?}
    E -- no --> F[Order cancelled, stock released - E02]
    E -- yes --> G[Order paid - E02]
    G --> H[Warehouse ships - E03]
```

## Capabilities Matrix

| ID | Capability | Owning Epics | OKRs Moved |
|---|---|---|---|
| **CAP-1** | Place and view an Order | E01 | OKR-2 |
| **CAP-2** | Reserve stock | E01 | OKR-2 |
| **CAP-3** | Release stock | E02 | OKR-1 |
| **CAP-4** | Collect payment | E02 | OKR-1 |
| **CAP-5** | Ship a paid Order | E03 | OKR-3 |

## Epic map

### E01: Place an order

Owns CAP-1 and CAP-2. A customer places an Order that holds real stock, then views its status. **Check:** an Order for available stock is Placed; an Order for too many units is refused, with stock unchanged. Moves OKR-2. Needs nothing from other epics.

Saved for this epic:
- If any Product in the Order is short of stock, refuse the whole Order. No part-orders.

### E02: Pay for an order

Owns CAP-3 and CAP-4. A customer pays, and a failed payment undoes the Order. **Check:** a failed payment leaves the Order Cancelled and its stock available again. Moves OKR-1. Needs the Placed Order and Reservation from E01.

Saved for this epic:
- An unpaid Order holds its stock for 15 minutes. Then the system cancels the Order and releases the stock.
- If the payment provider does not answer, the Order stays Placed. The system checks the result with the provider before it retries or cancels.

### E03: Ship an order

Owns CAP-5. A warehouse worker dispatches paid Orders. **Check:** a Paid Order becomes Shipped; an unpaid Order cannot. Moves OKR-3. Needs the Paid Order from E02.

**Start with E01.** Both other epics depend on its Order and Reservation.

## Deferred decisions and risks

No question is open.

- **OQ-1 (payment provider never answers) and OQ-2 (how long unpaid stock is held):** settled; the answers are saved under E02.
- **OQ-3 (how users are identified):** settled by AD-7 in the [architecture](../arch-spine-order-management/arch-spine-order-management.md).

**Risk:** two customers order the last unit at the same moment. AD-3 in the architecture answers this.

## Assumptions

The user accepted these John-proposed defaults as a group. None is based on real shop data.

- **Problem and users:** the product is new; it serves customers and warehouse workers, not sellers or business buyers.
- **OKRs:** every target in OKR-1, OKR-2 and OKR-3.
- **Scope:** the "Later" and "Never" lists.
- **Invariants:** INV-2, INV-3, INV-4 and INV-5. The user confirmed INV-1 directly.
- **Shared nouns:** the states and record holders, and a simulated payment provider.
- **Epic map:** the split into E01, E02 and E03, and their order.
