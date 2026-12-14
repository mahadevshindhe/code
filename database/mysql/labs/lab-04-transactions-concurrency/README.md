# Lab 04 – Transactions and Concurrency (topics 35–48)

Docs: [04-transactions-and-concurrency.md](../../docs/04-transactions-and-concurrency.md)

Concurrency bugs only show up when two sessions interleave. This lab has two parts:

1. **Single-session exercises**, answered in `solutions.sql`.
2. **Two-session scenarios** in `scenarios/`. Sessions A and B are separate scripts. `SLEEP` calls keep their statements in a fixed order, so each anomaly reproduces every time.

## Part 1 – single session (topics 35–38, 44)

Run: `docker compose exec -T mysql mysql -uroot -proot -t shop < lab-04-transactions-concurrency/solutions.sql`

**4.1 (topics 35, 36).** Check `autocommit`. Start a `READ ONLY` transaction and try to update. Find your own transaction in `information_schema.innodb_trx`: when does it get a `trx_id`?

**4.2 (topic 37).** Show that an error inside a MySQL transaction does **not** abort it: the earlier statements are still committable. Compare with PostgreSQL, where an error aborts the whole transaction.

**4.3 (topic 38).** Read the current isolation level at global and session scope, change it for the session, and change it for the next transaction only.

**4.4 (topic 44).** Inside one RR transaction, read the same row with a plain `SELECT` and with `FOR SHARE`. Which one takes locks? (Scenario 03 shows the two returning different values.)

## Part 2 – two-session scenarios

Run them with Git Bash, WSL, macOS or Linux, from this folder:

```bash
./run-scenario.sh 01-dirty-read      # one scenario
./run-scenario.sh all                # all ten (about 40 s)
```

Output lines are prefixed `[A]` or `[B]`. Each step prints its time and the result you should **expect**. Read the A and B scripts side by side and predict each result before you run it. To do it by hand instead, open two terminals with `docker compose exec mysql mysql -uroot -proot shop`, run `scenarios/setup.sql`, then paste the A and B statements in time order.

| Scenario | Topics | What you see |
|---|---|---|
| `01-dirty-read` | 39, 43 | READ UNCOMMITTED reads a value that is later rolled back |
| `02-non-repeatable-read` | 40, 41, 44 | RC re-reads see new commits; RR keeps one snapshot (MVCC) |
| `03-phantom-current-read` | 41, 43 | RR snapshot hides a new row, `FOR SHARE` and `UPDATE` see it, and your own UPDATE makes it visible |
| `04-lost-update` | 41, 43, 45 | Read-modify-write in the app loses an update at RR; an atomic `UPDATE` fixes it |
| `05-pessimistic-locking` | 45, 46 | `FOR UPDATE` blocks, `NOWAIT` fails fast (3572), `SKIP LOCKED` skips; inspect `sys.innodb_lock_waits` and `data_locks` |
| `06-deadlock` | 47 | Opposite lock order gives error 1213; one transaction is rolled back |
| `07-gap-locks` | 48 | An RR range `FOR UPDATE` blocks inserts into the gaps (1205); RC does not |
| `08-optimistic-locking` | 45 | A version check makes the second writer update 0 rows, then retry |
| `09-write-skew` | 43 | Both doctors go off call under snapshot reads; `FOR UPDATE` on the read set prevents it |
| `10-metadata-lock` | 46 | An open transaction blocks `ALTER TABLE`; `lock_wait_timeout` keeps it from hanging |

## Questions
1. In scenario 03, why does the snapshot count change after B's own `UPDATE`?
2. In scenario 06, which session became the victim, and how would your Java code retry it? (Lab 08, `DeadlockRetryTest`.)
3. In scenario 07, list the lock rows from `data_locks` at RR. Which one is the gap lock, and which index record bounds it?
4. Scenario 04 runs at REPEATABLE READ. Why does RR not prevent the lost update?
5. After scenario 06, run `SHOW ENGINE INNODB STATUS\G` and read the *LATEST DETECTED DEADLOCK* section. The server also logs every deadlock (`innodb_print_all_deadlocks=ON`): `docker compose logs mysql | grep -A30 DEADLOCK`.
