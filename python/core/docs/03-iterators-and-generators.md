# Level 3 – Iterators, generators and lazy data processing

Topics 21–30. Lab: [`lab03_iterators.py`](../labs/pylabs/lab03_iterators.py).

---

## 21. Iterable vs iterator

| | Iterable | Iterator |
|---|---|---|
| Must define | `__iter__` returning an iterator | `__next__` and `__iter__` returning `self` |
| Passes | many | **one**: exhausted afterwards |
| Examples | `list`, `dict`, `str`, `range`, `Countdown` (lab) | file objects, generators, `map`, `zip`, `iter(list)` |

```python
it = iter([1, 2])
list(it), list(it)     # [1, 2], []   <- the classic "my data disappeared" bug
```

**Pitfall.** A function that iterates its argument twice (for example to validate it and then process it) silently gets nothing on the second pass when given a generator. Either document that it needs a re-iterable `Collection`, or materialise it once with `items = list(items)`.

---

## 22. How `for` really works

```python
it = iter(obj)
while True:
    try:
        x = next(it)
    except StopIteration:
        break
    ...
```

Extra forms:

- `iter(callable, sentinel)`: call until the sentinel comes back. `for block in iter(lambda: f.read(8192), b""):` reads a file in chunks.
- `next(it, default)` avoids `StopIteration`.
- `for … else`: the `else` runs if the loop finished without `break` (search loops).

---

## 23. Generators

A function containing `yield` returns a **generator** object when called. Its body doesn't run until the first `next()`. Each `yield` suspends the frame, locals included.

```python
def countdown(n):
    while n > 0:
        yield n
        n -= 1
```

Consequences:

- **Lazy validation.** In the lab, `chunked([], 0)` raises nothing until the first `next()`. If you need eager argument checks, split the function into a normal function that validates and an inner generator.
- **Constant memory.** A generator over 10 GB of log lines uses a few hundred bytes.
- `return value` inside a generator becomes `StopIteration.value`.

---

## 24. Comprehensions and generator expressions

```python
[f(x) for x in xs if p(x)]       # list
{k: v for k, v in pairs}         # dict  (later keys win)
{x for x in xs}                  # set
(f(x) for x in xs)               # generator expression: lazy
sum(x * x for x in xs)           # parentheses can be dropped when it's the sole argument
```

- Nested: `[(i, j) for i in a for j in b]` reads left to right, like nested `for` loops.
- More than two `for`/`if` clauses usually reads better as a loop or a named generator function.
- Comprehensions have their own scope. Inlined in 3.12 for speed.

---

## 25. `yield from` and delegation

`yield from sub` yields everything from `sub`, **forwards** `send()`/`throw()`/`close()` to it, and evaluates to its return value.

```python
def flatten(items):
    for item in items:
        if isinstance(item, (list, tuple)):
            yield from flatten(item)
        else:
            yield item
```

`yield from` is what made generator-based coroutines possible (asyncio's ancestor). Today you use it for recursive traversal and for composing generators.

---

## 26. `send`, `throw`, `close`: generators as coroutines

```python
avg = running_average()
next(avg)            # prime: run to the first yield
avg.send(10)         # -> 10.0
avg.send(20)         # -> 15.0
```

- `gen.send(v)` resumes the generator, with `v` as the value of the `yield` expression.
- `gen.throw(exc)` raises inside the generator at the paused `yield`.
- `gen.close()` raises `GeneratorExit` inside it, so its `finally` blocks run.

**Senior view.** These are the mechanics under `async`/`await` (topic 68) and `contextlib.contextmanager` (topic 50). In application code, prefer `async def` or a class. Hand-rolled send-based coroutines are hard to read.

---

## 27. `itertools` (and recipes)

| Need | Tool |
|---|---|
| infinite counters, cycles | `count`, `cycle`, `repeat` |
| slice a lazy stream | `islice(it, start, stop, step)` |
| batches | `batched(it, n)` (3.12; `strict=True` in 3.13) |
| windows | `pairwise` (3.10), deque-based `sliding_window` (lab) |
| flatten one level | `chain.from_iterable` |
| running totals | `accumulate` |
| group *consecutive* equal keys | `groupby` (sort first to group all) |
| combinatorics | `product`, `permutations`, `combinations` |
| conditional slicing | `takewhile`, `dropwhile`, `filterfalse`, `compress` |
| split one iterator into many | `tee` (buffers: memory grows if the copies drift apart) |

The `itertools` docs "recipes" section (`unique_everseen`, `roundrobin`, `partition`…) ships as the `more-itertools` package.

---

## 28. Lazy pipelines

Chain generators so that each stage pulls one item at a time:

```python
def slowest_by_service(lines):
    for rec in parse(grep(lines, "ERROR")):
        ...
```

The lab proves laziness: asking for the first parsed record reads only two lines from the source.

**Senior view.** This is the stream-processing model (Unix pipes, Kafka consumers, ETL) inside one process. It keeps memory flat and starts producing output immediately. Limits: it's single-threaded and single-pass, and error handling has to live inside the stages. For columnar or numeric data, vectorised libraries (pandas, Polars, NumPy) beat per-item Python by 10–100×.

---

## 29. Generator cleanup and PEP 479

- `try/finally` (or `with`) inside a generator runs on exhaustion, on `close()`, and when CPython garbage-collects a partly consumed generator. Don't rely on the last one on PyPy or inside reference cycles: call `close()`, or use `contextlib.closing(gen)`.
- **PEP 479 (3.7):** a `StopIteration` that escapes a generator body becomes `RuntimeError`. That stops a stray `next()` inside a generator from silently ending the iteration.

```python
def bad():
    yield next(iter([]))     # RuntimeError, not a silent stop
```

---

## 30. The `collections` toolbox

| Type | Use |
|---|---|
| `deque(maxlen=n)` | O(1) appends/pops at both ends; ring buffer; BFS queue |
| `Counter` | multiset: `most_common`, `+`, `-`, `&`, `|`, `total()` (3.10) |
| `defaultdict(list)` | grouping without `setdefault` |
| `OrderedDict` | `move_to_end`, `popitem(last=False)`: LRU building block (lab08). Plain `dict` keeps insertion order since 3.7 |
| `ChainMap` | layered lookups: CLI args → env → config → defaults |
| `namedtuple` / `typing.NamedTuple` | immutable records that are also tuples |

`heapq` (priority queues, `nlargest`) and `bisect` (sorted insertion and search, with `key=` since 3.10) complete the toolbox.

---

### Check yourself

1. Why does `lab.chunked([], 0)` not raise until `next()`? How would you make it raise eagerly?
2. What three things does `yield from` do that a `for … yield` loop doesn't?
3. Group a log stream by service with `groupby`: what goes wrong if the stream isn't sorted?
4. When is a generator pipeline the wrong tool?
