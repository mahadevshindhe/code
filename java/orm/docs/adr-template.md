# ADR-NNN: Persistence approach for <system>

- **Status:** proposed | accepted | superseded by ADR-NNN
- **Date:** YYYY-MM-DD
- **Deciders:**

## Context

What the system does with data. Include numbers: reads and writes per second, data size, growth, largest aggregate.

- Read/write ratio:
- Consistency needs (what may be stale, and for how long):
- Who owns the schema:
- Team experience:

## Options considered

| Option | For | Against | Evidence (spike, benchmark, past project) |
|---|---|---|---|
| | | | |

## Decision

We will use … for writes and … for reads, because …

## Rules that follow

- Transaction boundary:
- Entities may be used in (layers):
- Default fetch policy, and how statement counts are checked:
- Locking strategy, and who handles conflicts:
- Caching (what, expiry, invalidation):
- Schema migration tool and process:

## Consequences

**Easier:**

**Harder:**

## Revisit when

A measurable trigger, for example "p95 of the search endpoint exceeds 300 ms".
