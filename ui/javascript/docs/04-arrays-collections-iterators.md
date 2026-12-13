# 04 — Arrays, collections, iterators

- `map`: transform each item.
- `filter`: retain matching items.
- `reduce`: accumulate into one result.
- `find`: first matching item.
- `some` / `every`: predicate checks.
- `Map`: key-value collection with arbitrary keys.
- `Set`: unique values.
- `WeakMap` / `WeakSet`: weakly-held object keys/values for specific lifecycle use cases.
- Iterables expose `Symbol.iterator`; generators make iterator creation convenient.

Prefer readable pipelines; avoid dense `reduce` expressions when a simple loop is clearer.
