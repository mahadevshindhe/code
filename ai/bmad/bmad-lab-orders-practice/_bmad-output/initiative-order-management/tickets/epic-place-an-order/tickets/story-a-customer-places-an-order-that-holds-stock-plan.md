---
title: 'A customer places an order that holds stock'
type: feature
ticket: '1'
created: '2026-12-20'
status: built
baseline_revision: '8ea5edd5ac2764ecbeb5d5674fef4ced630e9999'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context: ['_bmad-output/initiative-order-management/arch-spine-order-management/arch-spine-order-management.md']
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-01, E01-REQ-02, E01-REQ-03, E01-REQ-04, E01-REQ-05, E01-REQ-06, E01-REQ-09, E01-REQ-10, INV-2, INV-5, OKR-2

**Problem:** No application exists. A customer cannot order, and nothing stops two customers buying the same unit.

**Approach:** Create the Spring Boot project with the `inventory` and `ordering` modules. `POST /orders` reserves stock and creates the Order in one transaction.

## Boundaries & Constraints

**Always:**
- INV-2: reserve with one conditional update per Product, in ascending SKU order (AD-3).
- INV-5: write history in the same transaction as the state change (AD-4).
- Prices come from `inventory`, never from the request (AD-8). The customer id comes from the login (AD-7).
- Submitting the same Order twice creates two Orders.

**Never:**
- View an Order: story 1.2. Payment, expiry, releasing stock: epic 2. Shipping: epic 3.
- An API for adding Products or stock. Part-orders. Modulith events.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-01, 02 | Place an Order | 2 units; 5 available | 201, PLACED; 3 available; Reservation HELD | None |
| E01-REQ-03 | Price changes later | Price changed after placing | Order keeps its price and total | None |
| E01-REQ-04 | One Product short | Two Products, second short | Nothing stored; both stocks unchanged | 409 |
| E01-REQ-05 | Invalid Order | No lines; unknown Product; repeated Product; quantity 0 or 1.9 | Nothing stored; stock unchanged | 400 |
| E01-REQ-06, INV-5 | History | Order placed | One record with time and reason | None |
| E01-REQ-09 | Wrong login | None; wrong password; warehouse | Refused | 401; 401; 403 |
| E01-REQ-10 | Response time | Order placed | Request metric count rises by 1 | None |
| INV-2 | Race for the last unit | 10 simultaneous Orders, 1 available | 1 placed, 9 refused, 0 available | 409 |

</frozen-after-approval>

## Code Map

- No code exists. Dependency names come from start.spring.io for Spring Boot 4.2.1.

## Tasks & Acceptance

**Execution:**
- [x] `pom.xml`, `compose.yaml`, `src/main/resources/application.yaml` -- project and local database -- first story needs them
- [x] `src/main/resources/db/migration/V1__place_order.sql` -- tables and three sample Products -- the database enforces stock >= 0
- [x] `src/main/java/com/example/orders/inventory/` -- reserve stock, return prices -- AD-3, AD-8
- [x] `src/main/java/com/example/orders/ordering/` -- endpoint, Order, history -- AD-2, AD-4
- [x] `src/main/java/com/example/orders/SecurityConfig.java` -- practice logins and roles -- AD-7
- [x] `src/test/java/com/example/orders/` -- one test per matrix row, plus the module boundary test -- AD-1

**Acceptance Criteria:**
- AD-1: IF a module uses another module's internal class, THEN the build shall fail.
- E01-REQ-10 (OKR-2): WHEN the warehouse login reads the request metric, the system shall show the 95th percentile.

## Implementation Notes

- Test runs can fail with `ClassNotFoundException` or "Unresolved compilation problems" while VS Code is open: its Java extension compiles into the same `target/` folder. A build in a separate copy is reliable.
- `accept-float-as-int: false` is set because JSON quantity 1.9 could otherwise become 1.
- The server listens on 127.0.0.1 only, because the practice logins are plain text.
- Implemented in the main session, without a subagent.

## Plan Change Log

## Review Triage Log

| # | Finding | Verdict | Route | Evidence |
|---|---|---|---|---|
| 1 | OKR-2 percentile adds up across statuses | medium | patch | `MetricsEndpoint.mergeFunction` sums everything except MAX. Now one timer per endpoint. |
| 2 | OKR-2 percentile covers one minute, not a week | medium | patch | Live: the reading fell to 0 after 75 s idle. Now kept 7 days; live reading unchanged after 75 s. Still lost on restart (marked `shortcut:`). |
| 3 | Percentile test checks only for 200 OK | medium | patch | Read the test. It now checks one timer, the count for 201, 409 and 400, and a value above 0. |
| 4 | Unknown Product can get 409 instead of 400 | medium | patch | `reserve` stopped at the first problem in SKU order. Unknown Products are now checked first. |
| 5 | Refused logins are not timed under `/orders` | low | rejected | Live: a 401 is recorded as `UNKNOWN`. No Order is processed, and a fix would add code for no user benefit. |
| 6 | Race test never checks the 409 answers | low | patch | It called the service directly. It now sends HTTP requests. |
| 7 | No test for double submission or SKU order | medium | patch | Both tests added. Removing the SKU order now fails with "deadlock detected". |
| 8 | "Nothing stored" check skips history | low | rejected | A foreign key makes history without an Order impossible. |
| 9 | History time is checked only for not null | low | patch | The test now checks that the time falls within the test. |

Tests proved by breaking the code in a copy: SKU order, single timer, stock condition and module boundary. Each break failed the test that guards it.

## Design Notes

`Inventory.reserve(orderId, quantities)` is the only call between the modules. It returns unit prices, so `ordering` needs no second lookup.

## Verification

**Commands:**
- `mvn verify` -- expected: all tests pass on PostgreSQL in Docker
