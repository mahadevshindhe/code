# Lab 03: Mapping and Aggregates

**Read first:** [Mapping and aggregates](../../docs/03-mapping-and-aggregates.md) · **Database:** H2 · **Run:** `mvn test -pl lab-03-mapping` from `labs/`

## Objective

Map an aggregate so that its rules cannot be bypassed, and compare inheritance strategies by looking at the tables.

## Code tour

| File | Shows |
|---|---|
| `PurchaseOrder` | aggregate root, cascade, orphan removal, customer held by id |
| `OrderLine` | owning side of the association |
| `Money` | value object as an embeddable record |
| `Payment` | `SINGLE_TABLE` inheritance |
| `Shipment` | `JOINED` inheritance |

## Exercises

1. Add `changeQuantity(sku, quantity)` to the root, rejecting quantities below 1.
2. Run with `-Dhibernate.show_sql=true` and compare the `from Payment` and `from Shipment` queries.
3. Give `OrderLine` a second `Money` (a discount) using `@AttributeOverride`.
4. Replace `Payment` inheritance with an enum and nullable fields. Is it better?

## Break it

- Remove `orphanRemoval = true`. What happens to the removed line?
- In the `OrderLine` constructor, stop setting `order`. Why does the save fail although the line is in the list?

## Architect questions

1. `PurchaseOrder` holds `customerId`, not a `Customer`. What do you gain and lose?
2. An order can now have 50,000 lines. Which parts of this design break?
