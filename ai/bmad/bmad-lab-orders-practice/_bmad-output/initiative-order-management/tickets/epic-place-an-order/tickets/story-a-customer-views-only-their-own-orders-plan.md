---
title: 'A customer views only their own orders'
type: feature
ticket: '2'
created: '2026-12-20'
status: built
baseline_revision: '16444124cf585b746741d89774a418335e7a4319'
route: full
route_source: pinned
risk: low
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context: ['_bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md']
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-07, E01-REQ-08

**Problem:** A customer can place an Order but cannot look at it afterwards.

**Approach:** Add `GET /orders/{id}`. It finds an Order only when both the Order id and the logged-in customer match, so another customer's Order looks the same as one that does not exist.

## Boundaries & Constraints

**Always:**
- The customer id comes from the login, never from the request (AD-7).
- Another customer's Order and an unknown Order get the same status and the same body.
- Prices and total come from the Order, not from current stock prices (AD-8).

**Never:**
- Change how story 1.1 places an Order and holds stock.
- A list of a customer's Orders, or the Order history in the answer. No requirement asks for them.
- Let the warehouse login read Orders. Epic 3 decides what the warehouse needs.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-07 | View own Order | Asha requests her Order of two Products | 200 with id, state, both lines with prices, and total | None |
| E01-REQ-07 | Price changed since | Stock price changed after placing | 200 with the original price and total | None |
| E01-REQ-08 | Another customer's Order | Ben requests Asha's Order | Same answer as an unknown Order | 404 |
| E01-REQ-08 | Unknown Order | Asha requests a random UUID | "Order not found" | 404 |
| E01-REQ-07 | Malformed id | Asha requests `/orders/abc` | Refused | 400 |
| E01-REQ-07 | Wrong login | No login; warehouse login | Refused | 401; 403 |

</frozen-after-approval>

## Code Map

- `src/main/java/com/example/orders/ordering/OrderController.java` -- add the endpoint. Reuse the `OrderView` record that `place` returns.
- `src/main/java/com/example/orders/ordering/OrderService.java` -- `place` stays unchanged.
- `src/main/java/com/example/orders/ordering/OrderRepository.java` -- empty `JpaRepository`; the new query goes here.
- `src/main/java/com/example/orders/ordering/Order.java` -- already stores `customerId`. `lines` is a lazy collection with no defined order.
- `src/main/java/com/example/orders/SecurityConfig.java` -- everything not listed is denied, so the new address needs a rule.
- `src/main/resources/application.yaml` -- `open-in-view: false`, so `lines` must be loaded by the query. Do not change it.
- `src/test/java/com/example/orders/ordering/PlaceOrderTest.java` -- pattern to follow: `MockMvc`, `httpBasic`, `PostgresTestConfiguration`.
- No database change: the Order id is already the primary key.

## Tasks & Acceptance

**Execution:**
- [x] `src/main/java/com/example/orders/ordering/OrderRepository.java` -- find by Order id and customer id, loading the lines -- one query cannot forget the owner check
- [x] `src/main/java/com/example/orders/ordering/Order.java` -- return lines in SKU order -- otherwise their order may change between requests
- [x] `src/main/java/com/example/orders/ordering/OrderService.java` -- add the lookup -- the controller keeps using only the service
- [x] `src/main/java/com/example/orders/ordering/OrderController.java` -- add `GET /orders/{id}`, 404 when nothing is found -- E01-REQ-07, E01-REQ-08
- [x] `src/main/java/com/example/orders/SecurityConfig.java` -- allow `GET /orders/*` for `CUSTOMER` only -- AD-7
- [x] `src/test/java/com/example/orders/ordering/ViewOrderTest.java` -- one test per matrix row -- E01-REQ-07, E01-REQ-08

**Acceptance Criteria:**
- E01-REQ-08: IF a customer requests another customer's Order, THEN the system shall return a body identical to the body for an unknown Order.
- Story 1.1: WHEN the full test suite runs, every story 1.1 test shall pass unchanged.

## Implementation Notes

- Implemented in the main session, without a subagent.
- Verified in a separate copy of the project, because VS Code was writing to `target/`.

## Plan Change Log

## Review Triage Log

Pass 1 (quick): no findings. The reviewer noted that `POST` returns lines in the submitted order and `GET` in SKU order; this follows the plan.

Tests proved by breaking the code in a copy: without the owner check, the E01-REQ-08 test got 200 instead of 404; without the SKU order, the E01-REQ-07 tests failed.

## Design Notes

- **404, not 403:** a 403 would confirm that the Order exists.
- **Owner check inside the query:** loading the Order first and comparing customers afterwards also works, but a later caller could skip the comparison.

## Verification

**Commands:**
- `mvn clean verify` -- expected: all tests pass on PostgreSQL in Docker. Run it in a separate copy while VS Code is open, because VS Code writes to the same `target/` folder.
