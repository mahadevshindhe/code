# Level 1: Python fundamentals

| Module | Shows | Architect's takeaway |
|---|---|---|
| `concepts/collections_idioms.py` | `defaultdict`, `Counter`, `ChainMap` | Layered config is a lookup chain, not a merge script |
| `concepts/decorators.py` | Retry with exponential backoff and full jitter | Without jitter, clients retry in lockstep and prolong the outage |
| `concepts/generator_pipeline.py` | Lazy chunking, parsing, `send()` | Memory depends on chunk size, not input size |
| `concepts/object_model.py` | Frozen slotted dataclass, descriptor, `__init_subclass__` | Value objects make invalid states hard to build |
| `concepts/typing_protocols.py` | Structural typing | Depend on behavior (`<`) rather than a base class |

**Trade-offs.** Generators can be consumed only once and defer errors to the point of use.
Retries multiply load: retry at one layer, and only for idempotent calls. Descriptors and
registration hooks hide control flow, so keep them for framework-like code.

**Enterprise scenario.** An ingestion service reads an unbounded feed in chunks, retries its
sink with jitter, and picks an exporter from a plugin registry.

## Exercises

Try these before opening `exercises/fundamentals_solutions.py`.

1. Flatten lists nested 50,000 levels deep without a `RecursionError`.
2. Write a `ttl_cache` decorator whose clock can be injected, so tests need no `sleep`.
