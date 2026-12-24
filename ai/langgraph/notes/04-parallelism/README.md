# 04: Parallelism

Nodes triggered in the **same superstep run concurrently** (threads for sync nodes, tasks for async nodes). There are two forms.

| Form | Branch count | Each branch's input | API |
|------|--------------|---------------------|-----|
| Static fan-out | Fixed at build time | Full state | several `add_edge(X, ...)` from one node |
| Dynamic map-reduce | Decided at runtime | **Custom payload per branch** | `Send("node", payload)` from a conditional edge |

## Static fan-out / fan-in (`fan_out_fan_in.py`)

```mermaid
flowchart LR
    START((START)) --> W[fetch_web]
    START --> D[fetch_docs]
    START --> B[fetch_db]
    W --> AGG[aggregate]
    D --> AGG
    B --> AGG
    AGG --> END((END))
```

```mermaid
gantt
    dateFormat X
    axisFormat %s
    section superstep 1
    fetch_web  :0, 1
    fetch_docs :0, 1
    fetch_db   :0, 1
    section superstep 2
    aggregate  :1, 2
```

- `add_edge(["fetch_web", "fetch_docs", "fetch_db"], "aggregate")` means **wait for all three**. With three separate `add_edge(x, "aggregate")` calls, `aggregate` runs once whenever any of them finishes in a step. That gives the same result only when all branches have the same length.
- `sources: Annotated[list, operator.add]` is **mandatory** here. Without it: `InvalidUpdateError: Can receive only one value per step`.

## Map-reduce with `Send` (`map_reduce_send.py`)

```mermaid
flowchart LR
    START((START)) -->|"fan_out returns<br/>[Send('summarize', {doc}) × N]"| S1[summarize #1]
    START --> S2[summarize #2]
    START --> S3[summarize ...N]
    S1 -->|summaries += | R[reduce]
    S2 --> R
    S3 --> R
    R --> END((END))
```

```python
def fan_out(state):
    return [Send("summarize", {"doc": d}) for d in state["documents"]]

builder.add_conditional_edges(START, fan_out, ["summarize"])
```

- Each `Send` carries its **own payload** (`WorkerState`), which need not match the overall state. The worker's return value is merged back into the **parent state** through reducers.
- `N` is decided at runtime: the LLM plans the sections, then workers write them. See [10 orchestrator-worker](../10-workflow-patterns/README.md).

## Transactional supersteps

If any node in a superstep fails, **no** update from that superstep is applied. With a checkpointer, the nodes in that step that succeeded are saved as *pending writes* and are **not re-run** on resume. Only the failed one runs again.

## Controlling concurrency

```python
graph.invoke(inp, {"max_concurrency": 4})   # cap parallel tasks (e.g. LLM rate limits)
```

## Pitfalls

- Results arrive in **non-deterministic order**. Sort them, or store `(index, value)` pairs if order matters.
- Branches of **different lengths** (a → b → c in parallel with x) desynchronize. Use `add_edge([...], join)` or `defer=True` on the join node (`add_node("join", fn, defer=True)`) so the join runs after all pending branches.
