# Lab 09: Reactive Access with R2DBC

**Read first:** [Reactive data access](../../docs/08-reactive.md) · **Database:** PostgreSQL (Docker) · **Run:** `mvn test -pl lab-09-reactive-r2dbc` from `labs/`

## Objective

Find out what you lose, and what becomes clearer, without a persistence context.

## Code tour

| File | Shows |
|---|---|
| `StockItem` | an immutable record with `@Version` |
| `StockService.reserve` | read, change, save and insert in one reactive transaction, with retry |
| `StockService.view` | the second query an ORM would hide |

## What the tests show

- Two reads give two instances, so there is no identity map.
- Changes are lost unless saved.
- `@Version` still rejects stale writes.
- 15 concurrent requests for 10 items reserve exactly 10.
- A failure rolls back both tables.

## Exercises

1. Write `viewAll()` for every item. Avoid creating your own N+1.
2. Replace the version check with `update … set quantity = quantity - :n where quantity >= :n` and compare retries.
3. Stream reservations as a `Flux` with `limitRate`, and log the requests.

## Break it

- Move `.as(transaction::transactional)` below `.retryWhen`. What happens to the retries?
- Remove `.as(transaction::transactional)`. Which test fails?

## Architect questions

1. Your service handles 200 requests per second with a pool of 20 connections. Would R2DBC help?
2. Compare this code with the same logic in JPA on virtual threads. Which would you rather support?
