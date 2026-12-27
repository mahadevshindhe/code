# 4. Fetching and Performance

Most ORM performance problems are too many statements or too much data. Both can be counted, so count them.

## N+1

```java
List<Author> authors = findAll();              // 1 statement
authors.forEach(a -> a.getBooks().size());     // + 1 per author
```

At 1 ms per round trip, 500 authors add half a second. It passes tests with 3 rows and fails in production.

| Fix | Statements for N authors | Use when | Watch out |
|---|---|---|---|
| Join fetch | 1 | one collection, moderate size | two collections multiply rows |
| Entity graph | 1 | same query, different fetch plans | same as join fetch |
| Batch fetching | 1 + N / batch size | several collections, or a safety net | still a few statements |
| Projection | 1 | read-only lists and reports | not updatable |

Changing the mapping to `EAGER` is not a fix. It applies to every use case, and JPQL queries still trigger extra selects.

## Paging with a collection fetch

`LIMIT` on a joined result cuts rows, not authors. How Hibernate handles it depends on the version:

- **Before 7.4:** reads every matching row and pages in memory, with only a log warning (`HHH90003004`).
- **7.4 and later:** applies the limit to authors in a subquery, where the dialect supports it. It still falls back to memory in some cases, such as ordering by a collection element.

Set `hibernate.query.fail_on_pagination_over_collection_fetch=true` so the fallback is an error, not an outage. The portable alternative is two steps: page over the ids, then fetch by those ids.

For deep pages, replace `OFFSET` with keyset paging (`where id > :last`), because the database still reads and discards the skipped rows.

## Writes

- Set `hibernate.jdbc.batch_size` (20 to 50 is a common start) and use sequence ids.
- Flush and clear every batch in long imports.
- Use one `update … where` statement for set-based changes, and remember that it bypasses the persistence context, `@Version` and entity callbacks.

## Make it measurable

1. **In tests:** assert the statement count, as Lab 04 does with Hibernate `Statistics`.
2. **In production:** export statement counts and connection pool wait time, and enable slow query logging.
3. **In review:** ask how many statements each endpoint runs, and how that grows with data.

## Discussion questions

1. An endpoint takes 2 s, and each query takes 1 ms. What do you suspect, and how do you confirm it?
2. Why can switching off Open Session in View reveal N+1 problems that were already there?

**Practise:** [Lab 04](../labs/lab-04-fetching/README.md), [Lab 06](../labs/lab-06-caching-batching/README.md). **More detail:** [querying](../../jpa-and-jta/03-jpa-querying-and-fetching.md), [performance](../../jpa-and-jta/05-jpa-performance-and-pitfalls.md).
