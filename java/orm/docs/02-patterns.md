# 2. The Patterns Inside an ORM

The names come from Martin Fowler's *Patterns of Enterprise Application Architecture*. Knowing them lets you predict how an unfamiliar ORM will behave.

| Pattern | What it does | In JPA/Hibernate |
|---|---|---|
| Data Mapper | domain objects do not know how they are stored | `EntityManager` |
| Active Record | the object saves itself: `user.save()` | Panache (Quarkus) offers this style |
| Identity Map | one instance per row per session | persistence context |
| Unit of Work | collects changes, writes them together | flush at commit |
| Lazy Load | loads related data on first access | proxies, lazy collections |
| Metadata Mapping | mapping described as data | annotations, `orm.xml` |
| Repository | collection-like access to aggregates | Spring Data |
| Query Object | a query built as an object | Criteria API, `Specification` |

## Data Mapper or Active Record

| | Data Mapper | Active Record |
|---|---|---|
| Domain model | can be free of persistence logic | tied to the table |
| Best for | rich business rules | CRUD-heavy, simple rules |
| Testing rules | no database needed | often needs one |
| Main risk | more moving parts | logic and storage grow together |

## Unit of Work: the consequences

```text
find ──► managed ──change field──► dirty ──flush──► UPDATE ──commit──► durable
             ▲                                                            │
             └── merge ◄──────────── detached ◄──── context closes ◄──────┘
```

1. **No `save()` is needed** for a managed entity. Dirty checking compares it with a snapshot.
2. **SQL runs later than your code.** A constraint violation can surface at commit, far from its cause.
3. **Detached changes are ignored** without any error.
4. **A rollback does not restore objects.** After an exception, discard the persistence context.
5. **Large contexts are slow.** Every flush checks every managed entity, so clear it periodically in batch jobs.

## Flush timing

| Mode | Flushes before | Use |
|---|---|---|
| `AUTO` (default) | commit, and queries touching affected tables | almost always |
| `COMMIT` | commit only | tuned cases that accept stale query results |

In Hibernate, native SQL is the weak spot: tell it which tables a native query touches, or flush first.

## Discussion questions

1. Why is a persistence context not thread-safe, and what does that mean for `@Async`?
2. A service loads 50,000 entities to update one column. Name two fixes and their trade-offs.

**Practise:** [Lab 02](../labs/lab-02-lifecycle/README.md).
