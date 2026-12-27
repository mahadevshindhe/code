# 7. Spring Data JPA, Migrations and Multi-tenancy

## What the repository hides

| You write | What happens | Watch out |
|---|---|---|
| `save(entity)` | `persist` if new, otherwise `merge` | with assigned ids and no `@Version`, it selects before inserting |
| `findById` in a transaction, then a setter | an `UPDATE` at commit | no `save()` needed |
| `findById` with no transaction | returns a detached entity | later changes are lost |
| `Page<T>` | a second `count` query | use `Slice` if you do not show a total |
| `@Modifying` query | bypasses the persistence context | consider `clearAutomatically` |
| `deleteAll()` | loads and deletes one by one | `deleteAllInBatch()` skips callbacks |

`@Transactional` works through a proxy, so self-invocation skips it. See [declarative transactions](../../jpa-and-jta/07-declarative-transactions.md).

## Choosing a query style

| Style | Good for |
|---|---|
| Derived method name | one or two conditions |
| `@Query` JPQL | fixed queries, joins, projections |
| `Specification` | search screens with optional filters |
| Native SQL, jOOQ | window functions, CTEs, vendor features |

If a method name needs a second line, use `@Query`.

## Schema migration

- A migration tool (Flyway or Liquibase) owns the schema. Hibernate only validates it: `ddl-auto=validate`.
- `ddl-auto=update` in production is unsafe. It is unreviewed, never drops or renames, and has no history.
- Never edit a migration that has run anywhere shared. Add a new one.

**Expand and contract** keeps rolling deployments safe, because old and new code run together for a while. To rename a column:

1. **Expand:** add the new column; the application writes both.
2. **Migrate:** backfill in batches.
3. **Switch:** read from the new column.
4. **Contract:** drop the old column in a later release.

## Multi-tenancy

| Model | Isolation | Cost per tenant | Fits |
|---|---|---|---|
| Database per tenant | strongest | highest | regulated, few large tenants |
| Schema per tenant | medium | migrations run once per schema | tens to hundreds |
| Shared tables, tenant column | weakest | lowest | many small tenants |

For shared tables, Hibernate's `@TenantId` fills the column on insert and filters entity queries. Three limits matter:

- **Native SQL is not filtered.** Lab 08 proves it.
- The tenant is captured when the session opens, so set it before the transaction starts.
- It is application-level protection. Add PostgreSQL row-level security when a leak would be serious.

Decide what a *missing* tenant means, and fail closed. In Lab 08, it reads nothing and the database rejects the write.

## Discussion questions

1. Your largest tenant is 60% of the data. How does that change the tenancy model?
2. How would you detect native queries that forget the tenant filter?

**Practise:** [Lab 08](../labs/lab-08-spring-data-jpa/README.md).
