# Lab 01: Build a Mini ORM

**Read first:** [Fundamentals](../../docs/01-fundamentals.md) · **Database:** H2 · **Run:** `mvn test -pl lab-01-mini-orm` from `labs/`

## Objective

Build the core of an ORM on plain JDBC, so nothing Hibernate does later looks like magic.

## Code tour

| File | Role |
|---|---|
| `EntityMetadata` | reads the mapping by reflection |
| `MiniSession` | identity map, snapshots, unit of work, flush |

`MiniSession.updateIfDirty` is the key method: compare the current state with the snapshot and update only what changed.

## Exercises

1. Empty `updateIfDirty` and rewrite it from the tests.
2. Add a `@Column("name")` annotation for columns named differently from the field.
3. Add a `@Version` field: include it in the `where` clause and throw when no row is updated.
4. Add `clear()`. What must happen to pending inserts?

## Break it

- Remove the identity map lookup in `find`. Which test fails, and what bug would users see?
- Store the entity itself as the snapshot instead of a copy of its values. Why does dirty checking stop working?

## Architect questions

1. Flush compares every managed entity. How does that scale when 100,000 are loaded?
2. This class updates only changed columns. Hibernate updates all columns by default. What does each choice favour?
3. A `java.util.Date` field changed in place would be missed here. Why?
