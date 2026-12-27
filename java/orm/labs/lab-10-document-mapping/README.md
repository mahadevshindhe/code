# Lab 10: Document Mapping with MongoDB

**Read first:** [Document mapping](../../docs/09-document-mapping.md) · **Database:** MongoDB (Docker) · **Run:** `mvn test -pl lab-10-document-mapping` from `labs/`

## Objective

Store an aggregate as one document, and handle what the database no longer handles for you.

## Code tour

| File | Shows |
|---|---|
| `OrderDocument` | embedded lines, a customer snapshot, a default for a field added later |
| `OrderRepository.pushLine` | an atomic update without a read |
| `OrderRepository.revenueBySku` | an aggregation pipeline in place of `JOIN` and `GROUP BY` |

## What the tests show

- The order and its lines are one document, read in one call.
- `@Version` rejects a stale `save`.
- `$push` changes the document without loading it.
- A document written before `channel` existed still loads.

## Exercises

1. Query for orders with `channel = "WEB"`. Is the old document found? Backfill it so that it is.
2. Add a confirmed status, and make `pushLine` refuse confirmed orders within the same atomic update.
3. Model the same order in PostgreSQL with a `jsonb` column, and compare.

## Break it

- Remove `$inc` from `pushLine`. Which later `save` now silently overwrites the new line?
- Remove `@Field(targetType = DECIMAL128)`. What is stored, and does the revenue query still work?

## Architect questions

1. The customer is renamed. Should `nameAtOrderTime` change?
2. Finance wants revenue by customer region. Where does the region come from?
3. Compare Lab 03 and this lab. Which aggregate was easier to map, and which would be easier to report on?
