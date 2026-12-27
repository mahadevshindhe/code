# Lab 04: Fetching and N+1

**Read first:** [Fetching and performance](../../docs/04-fetching-and-performance.md) · **Database:** H2 · **Run:** `mvn test -pl lab-04-fetching` from `labs/`

## Objective

Measure N+1, fix it in several ways, and choose between the fixes.

## What the tests show

Ten authors with three books each:

| Approach | Statements |
|---|---|
| naive lazy loading | 11 |
| join fetch | 1 |
| entity graph | 1 |
| batch fetching, size 5 | 3 |
| projection | 1, with no entities loaded |
| two-step paging | 2 |
| paging over a join fetch, Hibernate 7.4 | 1 |

Paging over a join fetch used to happen in memory. Hibernate 7.4 limits the authors in a subquery instead. Ordering by a collection element still forces the in-memory path, and `fail_on_pagination_over_collection_fetch` turns that into an error.

## Exercises

1. Run with `-Dhibernate.show_sql=true` and read the SQL for the paging test.
2. Change `AUTHORS` to 100. Which counts change?
3. Add a second collection, `awards`, and join fetch both. What does Hibernate say about two `List`s? What if they are `Set`s?
4. Write a keyset version of `pageWithBooks`.

## Break it

- Make `Author.books` eager. Does the naive test improve?
- Set `fail_on_pagination_over_collection_fetch` to `false`, then find the warning in the log.

## Architect questions

1. How would you stop N+1 from reaching production across 20 teams?
2. When is batch fetching a better default than join fetch?
