# Lab 07: CQRS with One Database

**Read first:** [Architecture](../../docs/06-architecture.md) · **Database:** H2 · **Run:** `mvn test -pl lab-07-cqrs` from `labs/`

## Objective

Separate the model that protects rules from the model that answers questions, without adding infrastructure.

## Code tour

| Side | Files | Style |
|---|---|---|
| Write | `SalesOrder`, `OrderCommands` | load the aggregate, call a method, commit |
| Read | `OrderReports`, `OrderSummary` | one query into a record, no entities |

The test checks that a report costs one statement and loads zero entities.

## Exercises

1. Add `cancel()` with the rule that only confirmed orders can be cancelled.
2. Add a "top customers by revenue" report. Did you need to touch the write model?
3. Rewrite `summaries` over a SQL view. What moves into the schema?

## Break it

- Rewrite `summaries` by loading `SalesOrder` entities and summing in Java. Which assertions fail?

## Architect questions

1. What measured evidence would justify a separate read store?
2. If you add one, users may not see their own change straight away. How do you handle that?
