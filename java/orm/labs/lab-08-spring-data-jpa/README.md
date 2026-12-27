# Lab 08: Spring Data JPA, Flyway and Multi-tenancy

**Read first:** [Spring Data JPA](../../docs/07-spring-data-jpa.md) · **Database:** PostgreSQL (Docker) · **Run:** `mvn test -pl lab-08-spring-data-jpa` from `labs/`

## Objective

Use the production stack while keeping sight of what it does underneath.

## Code tour

| File | Shows |
|---|---|
| `db/migration/*.sql` | Flyway owns the schema, Hibernate validates it |
| `InvoiceRepository` | `Page`, `Slice`, record projection, native query |
| `InvoiceSpecifications` | composable filters |
| `InvoiceService` | dirty checking, no `save()` on update |
| `TenantContext` | tells Hibernate the current tenant |

## What the tests show

- `Page` costs two statements and `Slice` costs one.
- Tenants cannot see each other's rows through entity queries.
- **Native SQL ignores the tenant filter.**
- With no tenant set, reads return nothing and the database rejects writes.

## Exercises

1. Add a `due_date` column in a `V3` migration. Start the test *before* updating the entity, then after.
2. Fix `countAcrossAllTenants` to count one tenant only.
3. Add PostgreSQL row-level security so that native SQL is safe too. Superusers bypass it, so connect as a different role.
4. Write a paged native query with `@Query(countQuery = …)`.

## Break it

- Rename `amount` in the entity only. When does the application fail, and is that the right moment?
- Call `callAs` *inside* a `@Transactional` method. Which tenant is used?

## Architect questions

1. How would you move one large tenant to its own database?
2. Where should the tenant come from in a web request, and why not from a plain header?
