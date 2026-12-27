# Lab 02: Entity Lifecycle

**Read first:** [Patterns](../../docs/02-patterns.md) · **Database:** H2 · **Run:** `mvn test -pl lab-02-lifecycle` from `labs/`

## Objective

Predict exactly when Hibernate writes to the database, and when it does not.

## What the tests show

| Situation | Result |
|---|---|
| change a managed entity | saved at commit, no `save()` |
| `persist` | id assigned now, `INSERT` at flush |
| query with pending changes | `AUTO` flushes first, `COMMIT` does not |
| change a detached entity | silently lost |
| `merge` | copies state to a *different* instance |
| rollback | the row reverts, the object does not |

## Exercises

1. Run with `-Dhibernate.show_sql=true` and match each statement to a line of test code.
2. Add a test that uses `em.detach` and then changes the entity.
3. Add a test showing that changes to the *argument* of `merge` after the call are not saved.
4. Change the id strategy to `IDENTITY`. Which tests fail, and why?

## Break it

- In `mergeCopiesStateOntoAnotherInstance`, swap the two `contains` assertions and explain the failure.

## Architect questions

1. A service method has no transaction, and "sometimes" saves changes. What is your first hypothesis?
2. After an exception, a team keeps using the same `EntityManager`. What can go wrong?
