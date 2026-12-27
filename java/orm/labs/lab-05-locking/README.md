# Lab 05: Optimistic and Pessimistic Locking

**Read first:** [Concurrency and caching](../../docs/05-concurrency-and-caching.md) · **Database:** PostgreSQL (Docker) · **Run:** `mvn test -pl lab-05-locking` from `labs/`

## Objective

Lose an update on purpose, then prevent it in two ways. Uses real PostgreSQL, because locking behaviour differs between databases.

## What the tests show

| Test | Result |
|---|---|
| no `@Version` | 100 + 10 + 5 = **105** |
| `@Version` | the second commit fails |
| optimistic with retry, 8 threads | all 80 deposits kept |
| pessimistic, 8 threads | all 80 kept, no retries |
| `SKIP LOCKED` | two workers claim different jobs |

## Exercises

1. Count the retries in the optimistic test. Try 2, 8 and 32 threads (`THREADS` also sets the pool size).
2. Implement the deposit as one atomic `update` statement and compare.
3. Build a transfer between two accounts, make it deadlock, then fix it with lock ordering.
4. Reproduce write skew with two "on call" rows, then prevent it.

## Break it

- Move the retry loop *inside* one transaction. Why can it never succeed?
- Set `maxAttempts` to 1 and watch deposits fail.

## Architect questions

1. A user edits a form for ten minutes. How does the version check cover that time?
2. At what conflict rate would you switch from optimistic to pessimistic?
3. When is a `SKIP LOCKED` table enough, and when do you need a message broker?
