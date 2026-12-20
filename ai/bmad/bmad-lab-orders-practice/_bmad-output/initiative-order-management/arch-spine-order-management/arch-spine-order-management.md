---
title: "Order Management Architecture"
template: arch-spine
version: 1.0.0
status: final
created: "2026-12-20"
updated: "2026-12-20"
sources:
  - ../prd-order-management/prd-order-management.md
---

# Order Management Architecture

## Table of Contents

- [Context and inherited invariants](#context-and-inherited-invariants): what the PRD fixes
- [Coupling radar](#coupling-radar): epic details that affect other epics
- [Design paradigm and boundaries](#design-paradigm-and-boundaries): modules and who may call whom
- [Invariants and decisions](#invariants-and-decisions): AD-1 to AD-8
- [Consistency conventions](#consistency-conventions): shared defaults
- [Stack](#stack): versions
- [Structural seed and operations](#structural-seed-and-operations): folders, data, running it
- [Capability map](#capability-map): epic to module
- [Explicitly deferred decisions](#explicitly-deferred-decisions): what each epic decides later
- [Assumptions](#assumptions): accepted defaults

## Context and inherited invariants

This architecture serves the [Order Management PRD](../prd-order-management/prd-order-management.md). The PRD wins if the two disagree.

| PRD rule | Where this document answers it |
|---|---|
| Fast stock release (OKR-1): Passable 60 s, Good 5 s | AD-2 |
| Quick order response (OKR-2): Passable 1 s, Good 500 ms | AD-1, AD-3 |
| Few stuck orders (OKR-3): Passable 5%, Good 1% | Order history, AD-6 |
| Failed payment releases stock (INV-1) | AD-2 |
| No overselling (INV-2) | AD-3 |
| Pay before shipping (INV-3) | AD-4 |
| Charge once (INV-4) | AD-5 |
| Order history (INV-5) | AD-4, AD-6 |

## Coupling radar

| Epic note in the PRD | Effect on other epics |
|---|---|
| Refuse the whole Order if any Product is short (E01) | Reservation is all-or-nothing, so E02 always releases a whole Order |
| Unpaid Order holds stock for 15 minutes (E02) | E01 must record when the Order was Placed |
| Provider does not answer (E02) | Expiry must not cancel an Order whose Payment is Pending: AD-5 |

## Design paradigm and boundaries

**Modular monolith:** one Spring Boot application and one database, split into four modules with enforced boundaries.

```mermaid
flowchart TD
    P[payment] --> O[ordering]
    S[shipping] --> O
    O --> I[inventory]
    P --> X[(Payment provider, simulated)]
```

*Arrows show permitted calls. No module may call against an arrow.*

| Module | Owns | Other modules may ask it to |
|---|---|---|
| `inventory` | Stock Item, Reservation | Reserve, release or use an Order's stock |
| `ordering` | Order, Order history | Read an Order, mark it Paid or Shipped, cancel it |
| `payment` | Payment, 15-minute expiry | Nothing |
| `shipping` | Shipment | Nothing |

## Invariants and decisions

### AD-1 — One application, four modules

- **Binds:** all
- **Prevents:** network failures and distributed transactions between order, stock and payment records.
- **Rule:** Every module runs in one Spring Boot application. A module uses another module's public API only, never its tables or internal classes. A build test fails on a violation.
- **Why:** Nothing in the PRD needs separate scaling or separate teams. The boundaries allow a later split.

### AD-2 — State and stock change in one transaction

- **Binds:** all
- **Prevents:** a Cancelled Order that still holds stock.
- **Rule:** `ordering` changes the Order, its history and its Reservation in one database transaction through direct method calls. Modules do not use events for these changes.
- **Why:** When payment fails, cancellation and stock release commit together. This is inside the 5 s Good band.

### AD-3 — The database guards stock

- **Binds:** E01, E02
- **Prevents:** two customers both buying the last unit.
- **Rule:** `inventory` reserves with one conditional update per Product: reduce `available` only where `available >= quantity`. If any update changes no row, the whole transaction rolls back. `inventory` updates Products in ascending SKU order.
- **Why:** The check and the change are one step. A fixed order prevents deadlocks between Orders.

### AD-4 — Ordering owns every Order state change

- **Binds:** all
- **Prevents:** one epic skipping a state check or a history record that another epic relies on.
- **Rule:** Only `ordering` changes Order state. `ordering` locks the Order row, checks the transition and writes history in the same transaction. `ordering` refuses any transition the PRD state diagram does not show.

### AD-5 — One Payment per Order, never guessed

- **Binds:** E02
- **Prevents:** double charges, and cancelling an Order the customer paid for.
- **Rule:**
  1. A unique database constraint allows one Payment per Order.
  2. `payment` commits a Pending Payment before it calls the provider.
  3. `payment` sends the Payment id as the provider's idempotency key.
  4. `payment` never holds a database transaction open during a provider call.
  5. After a timeout, `payment` asks the provider for the result.
  6. Starting a Payment and expiring an Order both lock the Order row first.
  7. Expiry skips an Order whose Payment is Pending.

### AD-6 — Measures come from stored facts

- **Binds:** all
- **Prevents:** goals nobody can grade.
- **Rule:** Order history supplies the times for OKR-1 and OKR-3. Spring Boot's built-in HTTP request metrics supply OKR-2.

### AD-7 — Identity comes from the login, never the request body

- **Binds:** all
- **Prevents:** a customer reading or paying for another customer's Order.
- **Rule:** Spring Security authenticates every request with HTTP Basic and the roles `CUSTOMER` and `WAREHOUSE`. `ordering` takes the customer id from the login. A customer who requests another customer's Order receives 404.
- **Why:** HTTP Basic with local practice users needs no identity server. Replace it with OAuth2 tokens before any real use.

### AD-8 — The Order keeps its own price

- **Binds:** E01, E02
- **Prevents:** a customer setting the price, and a later price change altering an existing Order.
- **Rule:** `inventory` holds the unit price of each Stock Item. `ordering` copies that price onto the Order when the Order is Placed. `payment` charges the Order's stored total. No API accepts a price from a customer.

## Consistency conventions

| Concern | Convention |
|---|---|
| Packages | `com.example.orders.<module>`; subpackages are internal to the module |
| Ids | UUID for Order, Payment and Shipment; text SKU for Product |
| Money | `BigDecimal` in Java, `numeric(19,2)` in the database, one currency |
| Time | `Instant` in UTC, read from an injected `Clock` so tests can move time |
| Errors | Problem Details JSON (RFC 9457): 400 invalid input, 404 not found, 409 rule conflict |
| Database changes | Flyway scripts only; Hibernate validates and never alters tables |
| Table names | Prefixed by module, for example `ordering_order` |
| Tests | Business rules get unit tests; database rules run on real PostgreSQL through Testcontainers |

## Stack

Versions checked on 2026-12-20 against Maven Central and endoflife.date.

| Name | Version |
|---|---|
| Java | 25 (LTS) language level, built on the installed JDK 26 |
| Maven | 3.9.6 (installed) |
| Spring Boot | 4.2.1 |
| Spring Modulith | 2.2.0 (boundary test only) |
| PostgreSQL | 18 |
| Flyway, Hibernate, Testcontainers, JUnit | Managed by Spring Boot |

## Structural seed and operations

```text
pom.xml
compose.yaml                    # local PostgreSQL
src/main/java/com/example/orders/
  inventory/  ordering/  payment/  shipping/
src/main/resources/db/migration/
src/test/java/com/example/orders/
```

```mermaid
erDiagram
    ORDER ||--|{ ORDER_LINE : contains
    ORDER ||--|{ ORDER_HISTORY : records
    ORDER ||--|| RESERVATION : holds
    RESERVATION ||--|{ RESERVATION_LINE : lists
    STOCK_ITEM ||--o{ RESERVATION_LINE : supplies
    ORDER ||--o| PAYMENT : "paid by"
    ORDER ||--o| SHIPMENT : "sent as"
```

- **Environments:** a developer's machine only. Docker runs PostgreSQL.
- **Release check:** `mvn verify` passes, including the module boundary test.
- **Cost:** no paid services. The payment provider is a class inside the application.
- **Backups, scaling and hosting:** not needed until the project has real users.

## Capability map

| Epic | Capabilities | Modules | Governed by |
|---|---|---|---|
| E01 Place an order | CAP-1, CAP-2 | `ordering`, `inventory` | AD-1, AD-2, AD-3, AD-4, AD-6, AD-7, AD-8 |
| E02 Pay for an order | CAP-3, CAP-4 | `payment`, `ordering`, `inventory` | AD-2, AD-4, AD-5, AD-7, AD-8 |
| E03 Ship an order | CAP-5 | `shipping`, `ordering`, `inventory` | AD-2, AD-4, AD-7 |

## Explicitly deferred decisions

| Decision | Owner | Revisit when |
|---|---|---|
| Exact tables, endpoints and payloads | Each epic | The epic starts |
| What happens when a customer submits the same Order twice | E01 | E01 stories are written |
| How often to check expired and Pending Payments | E02 | E02 starts |
| Message broker or separate services | Architect | A module needs its own team or scaling |

## Assumptions

The user accepted the price source (AD-8) and HTTP Basic login (AD-7) directly. The user accepted the remaining decisions and conventions as a group, including the package name and the single currency.
