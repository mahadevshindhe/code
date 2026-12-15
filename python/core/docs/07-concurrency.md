# Level 7 – Concurrency and parallelism

Topics 63–74. Lab: [`lab07_concurrency.py`](../labs/pylabs/lab07_concurrency.py).

---

## 63. The three models

| Model | Unit | Best for | Scales to |
|---|---|---|---|
| `threading` / `ThreadPoolExecutor` | OS thread | blocking I/O, blocking C libraries | hundreds |
| `multiprocessing` / `ProcessPoolExecutor` | process | CPU-bound pure Python | number of cores |
| `asyncio` | coroutine (task) on one thread | high-concurrency I/O (sockets, HTTP, DB) | tens of thousands |

Start by classifying the workload as CPU-bound or I/O-bound, then find the scarce resource (DB connections, an API rate limit), as in [Java concurrency Level 1](../../../java/java-concurrency/docs/01-foundations.md).

---

## 64. The GIL, and free-threaded Python

In standard CPython, the **Global Interpreter Lock** lets only one thread execute Python bytecode at a time.

- I/O calls, `time.sleep`, and well-written C extensions (NumPy, hashlib, zlib) **release the GIL**, so threads do help I/O-bound work.
- Pure-Python CPU work doesn't run faster on more threads.
- The GIL does **not** make your code thread-safe. A switch can happen between any two bytecodes, so `x += 1` is a read-modify-write race. The lab's unsafe counter lost about 1,000 of 1,600 increments.

**Free-threaded CPython** (PEP 703): an optional `python3.13t` build in 3.13 (experimental) that became officially supported in 3.14 (PEP 779). It removes the GIL, at a single-thread cost of a few to ~10 percent, and C extensions must declare that they support it. Check with `sys._is_gil_enabled()`. Multiple interpreters (PEP 734, `concurrent.interpreters` and `InterpreterPoolExecutor` in 3.14) give another route to parallelism inside one process.

---

## 65. Threading primitives

```python
lock = threading.Lock()          # with lock: ...   (RLock if the same thread re-enters)
event = threading.Event()        # one-shot flag: shutdown signals
cond = threading.Condition()     # wait/notify on a predicate: cond.wait_for(lambda: ready)
sem = threading.BoundedSemaphore(10)   # cap concurrent access to a resource
q = queue.Queue(maxsize=100)     # thread-safe producer/consumer with back-pressure
local = threading.local()        # per-thread state
```

- `queue.Queue` is the safest way to share data: hand objects off instead of sharing them (lab: `BoundedQueueWorker`, a bounded queue with a sentinel shutdown).
- Daemon threads are killed abruptly at exit, so `finally` blocks don't run. Give non-daemon workers a stop `Event`.
- Single operations on built-in types (`list.append`, `dict[k] = v`) are atomic in CPython. Compound operations (`if k not in d: d[k] = …`) are not.

---

## 66. `concurrent.futures`

```python
with ThreadPoolExecutor(max_workers=8, thread_name_prefix="fetch") as pool:
    futures = {pool.submit(fetch, u): u for u in urls}
    for fut in as_completed(futures):           # results in completion order
        try:
            data = fut.result(timeout=5)
        except Exception as e:
            ...
```

- `pool.map(f, items)` returns results in input order, and **raises the first exception when you reach it in iteration**.
- Exceptions are stored in the future. If you never call `.result()`, they vanish silently.
- The `with` block calls `shutdown(wait=True)`. `shutdown(cancel_futures=True)` (3.9) drops queued work.
- Size I/O pools by the downstream limit (connection pool size, API quota), not by CPU count.

---

## 67. `multiprocessing` and process pools

```python
with ProcessPoolExecutor(max_workers=os.cpu_count()) as pool:
    results = list(pool.map(count_primes, limits, chunksize=16))
```

- Arguments, results and the function itself are **pickled**. Functions must be importable at module top level, so lambdas and closures fail.
- Start methods: `spawn` (Windows and macOS default) re-imports your main module, which is why scripts need `if __name__ == "__main__":`. `fork` is fast but unsafe with threads, so 3.14 switched the Linux default to `forkserver`. Write code that works under `spawn`.
- Pickling cost can exceed the work. Batch items with `chunksize`, and pass file paths or IDs rather than big objects, or use `multiprocessing.shared_memory`.
- For numeric work, vectorise with NumPy before reaching for processes.

---

## 68. asyncio fundamentals

```python
async def fetch(url) -> bytes: ...        # calling it creates a coroutine object; nothing runs yet
async def main():
    task = asyncio.create_task(fetch(u))  # schedule concurrently
    data = await task
asyncio.run(main())                        # create loop, run, clean up
```

- One thread, one **event loop**. A coroutine runs until it reaches an `await` that suspends, then other tasks run. Switches happen **only at `await`**, so code between awaits is atomic with respect to other tasks.
- Concurrency comes from **tasks** (`create_task`, `gather`, `TaskGroup`). A plain `await coro()` runs it sequentially.
- **Keep a reference to every task you create.** The loop holds only weak references, so a fire-and-forget task can be garbage-collected mid-flight. Use a `TaskGroup`, or a `set` plus `task.add_done_callback(set.discard)`.

---

## 69. Structured concurrency: `TaskGroup` and cancellation

```python
async with asyncio.timeout(2):                 # 3.11
    async with asyncio.TaskGroup() as tg:      # 3.11
        user = tg.create_task(get_user())
        orders = tg.create_task(get_orders())
# both done here; if either failed, the other was cancelled and an ExceptionGroup is raised
```

- Lab-proven: when one task fails, its sibling receives `CancelledError`, and the group raises `ExceptionGroup`. Handle it with `except*` (topic 47).
- Cancellation is delivered as `CancelledError` at the task's current `await`. **Don't swallow it**: clean up and re-raise. It's a `BaseException`, so `except Exception` won't catch it by accident.
- `asyncio.timeout()` cancels the block and raises the built-in `TimeoutError`.
- `asyncio.shield()` protects work that must finish (such as a commit) from outer cancellation. Use it sparingly.
- `gather(..., return_exceptions=True)` is the older, unstructured alternative: failures don't cancel siblings.

---

## 70. Limits, queues and hedging

```python
sem = asyncio.Semaphore(10)
async def guarded(c):
    async with sem:
        return await c
results = await asyncio.gather(*(guarded(c) for c in coros))    # at most 10 in flight, input order
```

- `asyncio.Queue(maxsize=n)` supports producers and consumers with back-pressure. `await q.join()` waits until every item has been `task_done()` (lab: `pipeline`).
- Hedged requests: `asyncio.wait(tasks, return_when=FIRST_COMPLETED)`, then cancel the losers **and await them** so their cleanup runs (lab: `first_completed`).
- asyncio primitives are **not thread-safe**. From another thread, use `loop.call_soon_threadsafe` or `asyncio.run_coroutine_threadsafe`.

---

## 71. Mixing sync and async

| Situation | Do |
|---|---|
| blocking call (file I/O, `requests`, CPU) inside a coroutine | `await asyncio.to_thread(func, *args)` (3.9), or `loop.run_in_executor(pool, …)` |
| call async code from sync code | `asyncio.run(main())` once at the entry point; never nest loops |
| async library is unavailable | run the sync client in a thread pool, and bound it with a semaphore |

A single `time.sleep(1)` or `requests.get` inside a coroutine **freezes every task** on that loop. Enable debug mode (`PYTHONASYNCIODEBUG=1`) to log callbacks slower than 100 ms.

---

## 72. Async iterators, generators and context managers

```python
async def stream_rows(conn):
    async with conn.cursor() as cur:            # __aenter__/__aexit__
        async for row in cur:                   # __aiter__/__anext__
            yield row                           # async generator
results = [r async for r in stream_rows(conn) if r.ok]
```

Async generators can't be cleaned up reliably by the GC. Close them explicitly with `contextlib.aclosing(agen)` (3.10) when you stop iterating early.

---

## 73. `contextvars`: request-scoped state

```python
request_id: ContextVar[str] = ContextVar("request_id", default="-")
token = request_id.set("abc")
try: ...
finally: request_id.reset(token)
```

Each asyncio task runs in a copy of the context, so values set in a request handler don't leak into other requests. `threading.local` *does* leak between tasks, because they share a thread. Use context variables for log correlation IDs, tenant IDs and tracing spans. `asyncio.to_thread` copies the context into the worker thread.

---

## 74. Choosing, and the common bugs

| Workload | Choice |
|---|---|
| a few dozen blocking HTTP or DB calls in a script | `ThreadPoolExecutor` |
| thousands of sockets, websockets, an async web framework | asyncio (with async drivers end to end) |
| CPU-heavy pure Python | `ProcessPoolExecutor`, NumPy/Polars, a native extension, or free-threaded 3.14 with care |
| background jobs that must survive restarts | a task queue (Celery, RQ, Dramatiq, arq), not threads |

Bug catalogue: blocking calls inside coroutines; lost fire-and-forget tasks; swallowed `CancelledError`; unbounded `gather` over 100k coroutines (it opens 100k sockets: use a semaphore); exceptions hidden in never-awaited futures; `fork` combined with threads; shared mutable state "protected" by the GIL.

---

### Check yourself

1. The GIL exists, yet the lab's counter loses updates. Explain why.
2. Why does `asyncio.gather` of 10,000 HTTP calls take down the downstream service, and what's the fix?
3. What happens to sibling tasks when one task in a `TaskGroup` raises?
4. Why does `ProcessPoolExecutor.map(lambda x: x * 2, ...)` fail?
