# Schema Migrations with Flyway

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

A **schema migration** is a versioned, ordered, immutable script that moves a database from one schema version to the next. The migration files live in the same repository as the code, so every build knows exactly which schema it expects.

**Flyway** keeps a history table (`flyway_schema_history`) in each database recording which migrations ran, when, and with what checksum. On `migrate` it applies whatever is pending, in version order.

| File | Kind | Behavior |
|---|---|---|
| `V3__expand_split_name.sql` | **Versioned** | Runs once, in version order; checksum recorded and verified forever |
| `R__customer_display_view.sql` | **Repeatable** | Re-runs whenever its checksum changes, after all versioned migrations. Use for views, functions, procedures |
| `V5__Lowercase_emails.java` | **Java migration** | `BaseJavaMigration` subclass for logic awkward in SQL |
| `U3__...sql` | Undo | Flyway Teams only; in practice, write a new forward migration instead |

Core commands: `migrate`, `info`, `validate` (checksums and ordering match the files), `baseline` (adopt an existing database at a version), `repair` (fix the history table after a failed migration or an intentional checksum change), `clean` (drop everything: disabled by default, keep it that way in production).

Liquibase is the main alternative: changelogs in XML/YAML/SQL with database-independent change types, rollback blocks and preconditions. Flyway is "plain SQL, in order"; both are supported by Spring Boot.

## 2. Why It Matters for an Architect

- **The schema is part of the release.** Every environment must reach the same schema through the same steps; manual DDL in production is how environments drift.
- **Rolling deployments mean two app versions run at once** against one schema. Every migration must be compatible with both the old and the new code. This is the **expand/contract** (parallel change) pattern.
- **Some DDL locks tables.** On a large, busy table an innocent `ALTER TABLE` can block writes for minutes. Migration review is a production-safety review.
- **Rollback is usually forward.** Once the new code has written data in a new shape, reverting the schema loses it. Plan "roll forward" fixes, and keep each step reversible by being additive.

## 3. Scenario: Renaming a Column Without Downtime (Expand / Contract)

The task: split `customer.name` into `first_name` and `last_name` while the service keeps running.

| Step | Release | Schema | Code |
|---|---|---|---|
| 1 | N | `name` | reads/writes `name` |
| 2 | **N+1 (expand)** | `V3`: add `first_name`, `last_name`, backfill | writes **both**, reads new columns (falls back to `name` if empty) |
| 3 | (job) | backfill any rows written by old instances during the rollout | |
| 4 | **N+2 (contract)** | `V4`: `NOT NULL` on new columns, drop `name` | reads/writes only new columns |

[`FlywayDemo`](src/main/java/com/sysdesign/flyway/FlywayDemo.java) runs it with real Flyway on H2:

1. `migrate` with `target = 3`: V1–V3 applied. **Both** the old app's query (`SELECT name ...`) and the new one (`SELECT first_name, last_name ...`) work. That is the property that makes the rollout safe.
2. Later, `migrate` to the latest: V4 drops `name`, and the Java migration V5 lowercases emails. The new query works and the old one now fails, which is fine because no old instance is left.

The same pattern covers: changing a column type (new column + dual write), splitting a table, renaming a table (new table + view or sync), and adding a `NOT NULL` column (add nullable → backfill → add constraint).

## 4. Scenario: Never Edit an Applied Migration

[`validateAfterEditingV2`](src/main/java/com/sysdesign/flyway/FlywayDemo.java) applies the migrations, appends a comment to `V2`, and runs `validate`: it **fails** with a checksum mismatch. Spring Boot validates on startup, so the application refuses to start.

That's deliberate: the file no longer describes what ran in production. Fix forward with a new `V6__...`. Use `repair` only to realign checksums after a reviewed, intentional change (for example, whitespace normalization).

## 5. Safe DDL on Large Tables

| Change | Risky form | Safe form |
|---|---|---|
| Add an index (PostgreSQL) | `CREATE INDEX` (blocks writes) | `CREATE INDEX CONCURRENTLY` in a migration with no transaction (`-- flyway:executeInTransaction=false` script config) |
| Add a column with a default | Fine in PostgreSQL 11+ and MySQL 8.0.12+ (metadata-only) | Older versions rewrite the table |
| Add `NOT NULL` | Full scan under lock | PostgreSQL: `ADD CONSTRAINT ... CHECK (col IS NOT NULL) NOT VALID`, then `VALIDATE CONSTRAINT` |
| Add a foreign key | Scans both tables under lock | `NOT VALID`, then `VALIDATE CONSTRAINT` |
| Change a column type | Table rewrite | New column + dual write + backfill + switch |
| Big backfill | One `UPDATE` in the migration | Batched job, outside the deploy |
| MySQL big `ALTER` | Blocking copy | `ALGORITHM=INSTANT/INPLACE, LOCK=NONE`, or gh-ost / pt-online-schema-change |

Always set a **lock timeout** for migrations (`SET lock_timeout = '5s'` in PostgreSQL): a migration waiting behind a long transaction blocks every query queued behind *it*.

## 6. Running Migrations in Production

- **Spring Boot** runs Flyway at startup when `flyway-core` is on the classpath (`spring.flyway.*`). Simple, but every pod races for the history-table lock, and a slow migration delays readiness probes.
- **Separate step:** a Kubernetes `Job`/init container, or a CI/CD stage running the Flyway CLI or Maven plugin before the rollout. Better for large or long migrations and clearer ownership.
- **Migration user:** the app user shouldn't own DDL; use a separate role for migrations.
- **Test against the real engine:** run migrations from an empty database and from a production-like snapshot in CI (Testcontainers), and use `@DataJpaTest` with `spring.jpa.hibernate.ddl-auto=validate` to check entities match the migrated schema.
- **Never** use `hibernate.ddl-auto=update` in production.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Tool | Flyway: plain SQL, minimal concepts | Liquibase: database-agnostic changelogs, rollbacks, preconditions |
| When to run | On app startup: zero extra infrastructure | Separate job: controlled, observable, decoupled from pod startup |
| Rollback | Undo scripts: symmetric, rarely tested, lose data | Roll forward only: one direction, compatible steps |
| Migration content | SQL: exact DDL for your engine | Java: complex logic, but must not depend on app classes |
| Data backfills | Inside migration: atomic with DDL, long locks | Separate batched job: safe, needs idempotency and monitoring |

## 8. Anti-patterns

- **Editing an applied migration**, or deleting one.
- **Breaking changes in one step** (rename/drop while the old version still runs).
- **`ddl-auto=update`** or manual DDL in production.
- **Java migrations that use entities or services** (they break when the code evolves).
- **Massive backfills inside the migration transaction.**
- **`clean` enabled** anywhere near production (`spring.flyway.clean-disabled=true` is the default; keep it).
- **Version conflicts between branches:** two `V7__` files. Use timestamps (`V20261215_1030__...`) or merge discipline; `outOfOrder=true` only as a deliberate choice.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Migrations at startup | Spring Boot + `flyway-core` (+ `flyway-database-postgresql` / `flyway-mysql` for those engines since Flyway 10) |
| CLI / build | Flyway CLI, `flyway-maven-plugin`, Gradle plugin, Flyway Docker image |
| Programmatic | `Flyway.configure().dataSource(...).locations(...).target(...).load().migrate()` (this module) |
| Schema check | `spring.jpa.hibernate.ddl-auto=validate` |
| Tests | Testcontainers + `@DataJpaTest` / `@SpringBootTest` with the real engine |
| Online DDL (MySQL) | gh-ost, pt-online-schema-change |
| Lint migrations | Squawk (PostgreSQL), Atlas lint |

## 10. Design Checklist

- [ ] Every schema change goes through a versioned migration in the repository
- [ ] Each migration is compatible with both the running and the next app version
- [ ] Destructive steps (drop, rename, `NOT NULL`) deferred to a later release
- [ ] Large-table DDL uses online/concurrent forms with a lock timeout
- [ ] Backfills batched and idempotent, outside the deploy path
- [ ] Migrations tested from empty and from a production-like snapshot in CI
- [ ] `validate` on startup; `clean` disabled; DDL runs under a dedicated role

## 11. Code Examples

| File | Scenario |
|---|---|
| [`V1__create_customer.sql`](src/main/resources/db/migration/V1__create_customer.sql), [`V2__seed_customers.sql`](src/main/resources/db/migration/V2__seed_customers.sql) | Initial schema and data |
| [`V3__expand_split_name.sql`](src/main/resources/db/migration/V3__expand_split_name.sql) | Expand: new columns + backfill |
| [`V4__contract_drop_name.sql`](src/main/resources/db/migration/V4__contract_drop_name.sql) | Contract: constraints + drop the old column |
| [`R__customer_display_view.sql`](src/main/resources/db/migration/R__customer_display_view.sql) | Repeatable migration (view) |
| [`V5__Lowercase_emails`](src/main/java/db/migration/V5__Lowercase_emails.java) | Java-based migration with a JDBC batch |
| [`Migrations`](src/main/java/com/sysdesign/flyway/Migrations.java) | Flyway API helpers: configure, info, query |
| [`FlywayDemo`](src/main/java/com/sysdesign/flyway/FlywayDemo.java) | Expand, contract, checksum validation failure |

### Run it

From `05-databases/` (needs Flyway and H2 in the local Maven repository or network access):

```bash
mvn test -pl schema-migrations-flyway
mvn dependency:copy-dependencies -DincludeScope=runtime -pl schema-migrations-flyway
java -cp "schema-migrations-flyway/target/classes:schema-migrations-flyway/target/dependency/*" com.sysdesign.flyway.FlywayDemo
```

On Windows use `;` instead of `:` in the classpath.

---

## 12. Interview Questions

1. **How does Flyway know what to run?**
   It scans the configured locations, compares versions with `flyway_schema_history`, and applies pending migrations in order, recording version, checksum, time and success.

2. **How do you rename a column with zero downtime?**
   Expand/contract: add the new column, dual-write and backfill, switch reads, then drop the old column in a later release once no old code runs.

3. **What happens if you edit an applied migration?**
   `validate` fails on the checksum mismatch and the app won't start. Add a new migration instead; use `repair` only for intentional, reviewed checksum changes.

4. **How do you roll back a bad migration?**
   Usually forward: a new migration that corrects it. Additive, backward-compatible steps make that safe; undo scripts are rarely trustworthy once data has changed.

5. **Should migrations run on application startup?**
   Fine for small services and fast migrations. For large tables or many replicas, run them as a separate deployment step so slow DDL doesn't block startup or race between pods.

6. **How do you add an index to a 500 GB PostgreSQL table?**
   `CREATE INDEX CONCURRENTLY` outside a transaction, with a lock timeout, monitored; it takes longer but doesn't block writes. Check for an `INVALID` index if it fails.

7. **Flyway vs Liquibase?**
   Flyway: SQL-first, versioned files, simple. Liquibase: abstract change types, rollback definitions, preconditions, multiple formats. Choice is mostly team preference and multi-engine needs.

8. **How do you adopt Flyway on an existing database?**
   Generate a baseline script of the current schema, run `baseline` at that version on existing databases, and use the script to build new ones.

---

## 13. References

- Flyway documentation: *Concepts*, *Migrations*, *Validate*, *Repair*, *Baseline*
- Martin Fowler / Danilo Sato, *ParallelChange* (expand/contract)
- Pramod Sadalage, Scott Ambler, *Refactoring Databases*
- PostgreSQL docs, *ALTER TABLE* (notes on locks) and *CREATE INDEX CONCURRENTLY*
- GitHub Engineering, *gh-ost: GitHub's online schema migration tool for MySQL*
- Spring Boot reference, *Database Initialization: Use a Higher-level Database Migration Tool*
