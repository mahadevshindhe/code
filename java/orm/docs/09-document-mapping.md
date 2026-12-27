# 9. Document Mapping (NoSQL)

Object-*document* mapping removes much of the impedance mismatch, since an aggregate can be stored as one document. It moves the difficulty elsewhere: to duplication, schema evolution and queries across aggregates.

## Embed or reference

| Embed when | Reference when |
|---|---|
| it is always read with the parent | it is used on its own |
| it lives and dies with the parent | many parents share it |
| the number is bounded | it grows without limit |
| you want the value *as it was* (price at order time) | you want the *current* value |

MongoDB limits a document to 16 MB, but unbounded arrays hurt well before that.

## Compared with JPA

| Concern | JPA | Spring Data MongoDB |
|---|---|---|
| Change tracking | automatic | none, call `save` |
| Atomic unit | transaction | one document; multi-document transactions need a replica set or sharded cluster |
| Optimistic locking | `@Version` | `@Version` |
| Joins | natural | `$lookup`, or duplicate the data |
| Schema enforcement | the database | mostly the application, plus optional validators |
| Schema change | migration script | tolerant reads, lazy or batch upgrade |

`save` replaces the whole document. For small changes under contention, use atomic operators such as `$push` and `$inc`. They bypass `@Version`, so increment it yourself.

## Schema evolution

"Schemaless" means the schema lives in your code, and old shapes stay in the database for years.

1. Read tolerantly: supply defaults for missing fields.
2. Write the new shape.
3. Backfill in the background if you need to query on the new field, because **a default applied in Java is invisible to queries**.

## Choosing

- **Documents fit** when aggregates are self-contained, shapes vary, and access is by key or within one aggregate.
- **Tables fit** when many-to-many relationships, ad hoc reporting or cross-aggregate constraints dominate.
- **Consider the middle:** a PostgreSQL `jsonb` column, mapped with `@JdbcTypeCode(SqlTypes.JSON)`, handles a flexible part of an otherwise relational model without a second database.

## Discussion questions

1. A customer changes their name. Which stored copies should change, and which must not?
2. The team wants MongoDB "to avoid migrations". What do they still have to do?

**Practise:** [Lab 10](../labs/lab-10-document-mapping/README.md).
