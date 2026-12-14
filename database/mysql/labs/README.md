# MySQL for Java Solution Architects — Coding Labs

Hands-on labs for the 107 topics in [`../docs`](../docs/README.md). Each lab maps exercises to topic numbers, and comes with reference answers you can run.

## Prerequisites

- Docker (Docker Desktop on Windows/macOS)
- A bash shell for the `.sh` scripts (Git Bash, WSL, macOS or Linux)
- Lab 08 only: JDK 21+ and Maven 3.9+

## The lab server (labs 01–05, 07)

```bash
cd labs
docker compose up -d       # MySQL 8.4 on localhost:3307 (3307 avoids clashing with a local MySQL)
                           # first start loads ~600k seed rows: give it about a minute
docker compose exec mysql mysql -uroot -proot shop
docker compose down -v     # wipe and start over
```

Seed data (`shared/02-seed.sql`): 10k customers, 1k products, 200k orders, ~400k order items, a 1,000-person org chart, JSON product attributes, and bank accounts.
The server runs with binlog + GTID, the slow query log (0.2 s), `sql_require_primary_key`, deadlock logging, and a keyring component for encryption at rest.
`shared/03-lab-util.sql` adds `try_sql('<statement>')`, which runs a statement and prints OK or the error code. The solution scripts use it to show failures without stopping.

## Labs

| Lab | Topics | Format | Run the reference answers |
|---|---|---|---|
| [01 Foundations](lab-01-foundations/) | 1–10 | SQL | `docker compose exec -T mysql mysql -uroot -proot -t shop < lab-01-foundations/solutions.sql` |
| [02 SQL and advanced querying](lab-02-sql-querying/) | 11–22 | SQL | `... < lab-02-sql-querying/solutions.sql` |
| [03 Internals, storage, indexes](lab-03-internals-indexes/) | 23–34 | SQL | `... < lab-03-internals-indexes/solutions.sql` |
| [04 Transactions and concurrency](lab-04-transactions-concurrency/) | 35–48 | SQL + two-session scenarios | `lab-04-transactions-concurrency/run-scenario.sh all` |
| [05 Performance engineering](lab-05-performance/) | 49–62 | SQL | `... < lab-05-performance/solutions.sql` |
| [06 HA and scalability](lab-06-ha-replication/) | 63–77 | Own containers: source/replica/recovery + InnoDB Cluster/Router | `setup-replication.sh`, `solutions.sh`, `cluster/…` |
| [07 Security and operations](lab-07-security-operations/) | 78–89 | bash + SQL | `lab-07-security-operations/solutions.sh` |
| [08 Java and Spring Boot](lab-08-spring-boot/) | 90–107 (+ 38–47, 55–62) | Spring Boot 4 + Testcontainers | `cd lab-08-spring-boot && mvn test` |

Suggested way to work: read the docs topic, do the exercise in the README yourself, then run the reference answer and compare.

## Findings from building these labs

These came out of running the labs and are worth remembering:
- **Keyset pagination:** MySQL does not use an index range for a row-constructor inequality `(a, b) > (?, ?)`. Write `a > ? OR (a = ? AND b > ?)` instead (lab 05, exercise 5.5).
- **Lock timeouts:** Hibernate's `jakarta.persistence.lock.timeout` hint has no effect on MySQL for positive values. InnoDB waits `innodb_lock_wait_timeout` (lab 08, `LockingStrategiesTest`).
- **Table encryption scope:** it does not cover the binlog. A marker string is still readable there after `ENCRYPTION='Y'` (lab 07, exercise 7.4).
- **Semisync fallback:** semisynchronous replication silently falls back to async after `rpl_semi_sync_source_timeout`. Alert on `Rpl_semi_sync_source_status` (lab 06, exercise 6.3).
- **Pooled session state:** session state (user variables, temp tables) survives across HikariCP borrowers (lab 08, `HikariPoolTest`).
