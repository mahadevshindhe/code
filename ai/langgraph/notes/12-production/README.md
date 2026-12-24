# 12: Production

What changes between a notebook demo and a service people rely on.

```mermaid
flowchart LR
    C[Client / UI] -->|HTTP / SSE stream| API["API layer<br/>FastAPI or LangGraph Server"]
    API -->|"invoke / astream<br/>thread_id per conversation"| G[Compiled graph]
    G --> LLM[(LLM provider)]
    G --> TOOLS[(Tools / APIs / DBs)]
    G <--> CP[("PostgresSaver<br/>checkpoints")]
    G <--> ST[("PostgresStore<br/>long-term memory")]
    G -.->|traces| OBS[LangSmith / OpenTelemetry]
```

## Reliability features (`retry_cache_async.py`)

| Feature | API | Notes |
|---------|-----|-------|
| **Retries** | `add_node(n, fn, retry_policy=RetryPolicy(max_attempts=3, retry_on=ConnectionError))` | Exponential backoff with jitter. By default it retries on most network and 5xx errors. |
| **Node caching** | `add_node(n, fn, cache_policy=CachePolicy(ttl=60))` + `compile(cache=InMemoryCache())` | Skips re-running a node on identical input. Use for expensive deterministic steps. |
| **Async** | `async def node(...)` + `ainvoke` / `astream` | Concurrent I/O. Use async throughout under an async web server. |
| **Durability** | `invoke(..., durability="exit" \| "async" \| "sync")` | When checkpoints are written: only at the end (fastest), in the background (default), or before each next step (safest). |
| **Concurrency cap** | `config={"max_concurrency": 5}` | Protects LLM rate limits during `Send` fan-outs. |
| **Recursion limit** | `config={"recursion_limit": 50}` | Upper bound on supersteps. |
| **Timeouts** | `graph.step_timeout = 30` (seconds) | Fails a superstep that hangs. |

```mermaid
stateDiagram-v2
    [*] --> Attempt1
    Attempt1 --> Attempt2: ConnectionError, wait initial_interval
    Attempt2 --> Attempt3: ConnectionError, wait × backoff_factor
    Attempt3 --> Success
    Attempt3 --> Failed: max_attempts reached
    Success --> [*]
    Failed --> [*]: exception raised, checkpoint keeps last good state
```

## Durable persistence

```bash
pip install langgraph-checkpoint-sqlite     # single process / local apps
pip install langgraph-checkpoint-postgres   # services
```

```python
from langgraph.checkpoint.sqlite import SqliteSaver
with SqliteSaver.from_conn_string("checkpoints.db") as saver:
    graph = builder.compile(checkpointer=saver)

from langgraph.checkpoint.postgres import PostgresSaver
with PostgresSaver.from_conn_string(DB_URI) as saver:
    saver.setup()                        # creates tables, run once
    graph = builder.compile(checkpointer=saver)
# async apps: AsyncPostgresSaver / AsyncSqliteSaver
```

**Fault tolerance:** if the process crashes mid-run, `graph.invoke(None, same_thread_cfg)` resumes from the last checkpoint. Writes from nodes that already succeeded in the failed superstep are kept and not re-run.

## Testing (`test_graph_units.py`)

```mermaid
flowchart TB
    U["Unit: call node functions directly<br/>classify({'number': 4})"] --> R["Router tests<br/>should_continue({...})"]
    R --> P["Partial graph:<br/>update_state(as_node=...) + interrupt_after"]
    P --> F["Whole graph:<br/>invoke + assert final state"]
    F --> E["LLM evals (offline datasets, LangSmith)"]
```

- Nodes are plain functions, so test them **without** a graph.
- Replace the LLM with a fake (`common/llm.py`) for deterministic tests.
- Use a **fresh checkpointer per test** (`InMemorySaver()`) so threads don't leak between tests.
- Test the middle of a graph: `update_state(cfg, values, as_node="X")` pretends `X` just ran, `interrupt_after=[...]` stops early, then `invoke(None, cfg)`.

```bash
pytest -q                                    # everything (from notes/)
pytest 12-production/test_graph_units.py -q  # just the unit tests
```

## Deployment options

| Option | What you get |
|--------|--------------|
| **Self-host with FastAPI** | Full control. You build the HTTP layer, streaming (SSE), auth and the checkpointer DB. |
| **LangGraph Server / Platform** (`langgraph.json` + `langgraph dev` / `langgraph up`) | Built-in API for threads, runs, streaming, cron, task queue, double-texting handling, and Studio UI for visual debugging |
| `langgraph dev` | Local dev server + LangGraph Studio; hot reload |

Minimal `langgraph.json`:

```json
{
  "dependencies": ["."],
  "graphs": { "agent": "./09-agents-and-tools/react_agent_from_scratch.py:graph" },
  "env": ".env"
}
```

## Observability

- **LangSmith:** set `LANGSMITH_TRACING=true` and `LANGSMITH_API_KEY`. Every node, LLM call and tool call is traced automatically.
- Add `run_name`, `tags` and `metadata` in `config` to filter traces per user or feature.
- `stream_mode="debug"` gives raw task and checkpoint events locally.

## Security checklist

- Treat **tool inputs from the LLM as untrusted**. Validate them, use least-privilege credentials, and gate destructive tools with `interrupt()` approval (see [06](../06-human-in-the-loop/README.md)).
- Scope `thread_id` and store namespaces **per user or tenant**. Never take them straight from client input without an auth check.
- Don't put secrets in state: checkpoints are persisted and may appear in traces.
- Keep `recursion_limit` and max-attempts counters so a confused agent can't run up unbounded cost.

## Production checklist

- [ ] Durable checkpointer (Postgres) with `setup()` run during deploy
- [ ] `thread_id` strategy tied to authenticated users
- [ ] Retry policies on LLM and network nodes; timeouts
- [ ] Bounded loops (attempt counters) and `recursion_limit`
- [ ] History trimming or summarization for long chats
- [ ] Streaming to the UI (`messages` + `updates`)
- [ ] HITL on irreversible actions
- [ ] Tracing (LangSmith or OTel) and evals on a fixed dataset
- [ ] Unit tests with a fake LLM in CI
