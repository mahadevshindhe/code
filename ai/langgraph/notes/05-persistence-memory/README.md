# 05: Persistence and Memory

| | **Checkpointer** (short-term) | **Store** (long-term) |
|-|------------------------------|-----------------------|
| Scope | One **thread** (`thread_id`) | **Across threads**, namespaced |
| Holds | The full graph state at every superstep | Arbitrary JSON documents: user profile, facts, preferences |
| Enables | Conversation memory, HITL, time travel, fault tolerance | Personalization, shared knowledge, semantic memory |
| Attach | `compile(checkpointer=...)` | `compile(store=...)` |
| Access in a node | Automatic | `get_store()` (or a `store` / `runtime` parameter) |
| Dev / prod classes | `InMemorySaver` / `SqliteSaver`, `PostgresSaver`, `RedisSaver` | `InMemoryStore` / `PostgresStore`, `RedisStore` |

```mermaid
flowchart TB
    subgraph T1["thread alice"]
        direction LR
        c0[ckpt -1] --> c1[ckpt 0] --> c2[ckpt 1] --> c3[ckpt ...]
    end
    subgraph T2["thread bob"]
        direction LR
        d0[ckpt -1] --> d1[ckpt 0] --> d2[ckpt 1]
    end
    STORE[("Store<br/>('users', 'u1', 'prefs') → name: Ada")]
    T1 <-.-> STORE
    T2 <-.-> STORE
```

## Checkpointer and threads (`checkpointer_threads.py`)

```python
graph = builder.compile(checkpointer=InMemorySaver())
cfg = {"configurable": {"thread_id": "alice"}}
graph.invoke({"turns": ["hi"]}, cfg)      # state saved under "alice"
graph.invoke({"turns": ["again"]}, cfg)   # continues from the saved state
```

A **thread** is like a conversation id. Each call on the same thread starts from the last checkpoint, and reducers merge the new input into it.

### The state API

| Call | Returns / does |
|------|----------------|
| `graph.get_state(cfg)` | `StateSnapshot(values, next, config, metadata, tasks, interrupts)` |
| `graph.get_state_history(cfg)` | Every checkpoint of a thread, **newest first** |
| `graph.update_state(cfg, values, as_node=None)` | Writes values (through reducers) as a new checkpoint and returns its config |
| `graph.invoke(None, cfg)` | Continues from the latest checkpoint without new input |

### Time travel and forking

```mermaid
gitGraph
    commit id: "-1 input"
    commit id: "0 remember"
    commit id: "1 done (turn 1)"
    branch fork
    commit id: "update_state: edited past"
    commit id: "branch → bot saw 4"
    checkout main
    commit id: "2 input again"
    commit id: "3 remember"
    commit id: "4 done (turn 2)"
```

1. Pick a past checkpoint from `get_state_history` (each has `config["configurable"]["checkpoint_id"]`).
2. Either **replay**: `graph.invoke(None, past.config)` re-executes steps after that checkpoint.
3. Or **fork**: `new_cfg = graph.update_state(past.config, {...})`, then `invoke(..., new_cfg)`. The original history stays intact.

### What a checkpoint contains

```mermaid
classDiagram
    class StateSnapshot {
        values: dict
        next: tuple~str~
        config: thread_id, checkpoint_ns, checkpoint_id
        metadata: source, step, writes, parents
        created_at: str
        parent_config
        tasks: PregelTask[]
        interrupts: Interrupt[]
    }
```

`metadata.source` is `input`, `loop` or `update`. `metadata.step` is the superstep number, with `-1` for the input checkpoint.

## Long-term memory with a Store (`long_term_store.py`)

```mermaid
sequenceDiagram
    participant U as User u1
    participant G as Graph
    participant S as Store
    U->>G: thread t1: "call me Ada"
    G->>S: put(("users","u1","prefs"), "name", {value: Ada})
    U->>G: thread t2 (new conversation): "hi"
    G->>S: get(("users","u1","prefs"), "name")
    S-->>G: Ada
    G-->>U: "hello Ada"
```

```python
store.put(namespace, key, value_dict)
store.get(namespace, key)            # Item | None
store.search(namespace_prefix, query="...", filter={...}, limit=10)
store.delete(namespace, key)

# Semantic search: give the store an embedding index
store = InMemoryStore(index={"embed": embeddings, "dims": 1536, "fields": ["text"]})
```

Namespaces are tuples, like folders: `("users", user_id, "memories")`. Scope them by user or org to avoid leaking data between tenants.

## Memory management for chat history

Message lists grow without bound. Common strategies:

| Strategy | How |
|----------|-----|
| Trim | `langchain_core.messages.trim_messages(messages, max_tokens=..., strategy="last")` before calling the LLM |
| Delete | Return `[RemoveMessage(id=m.id) for m in old]` from a node |
| Summarize | A node writes `summary` to state and removes old messages |
| `pre_model_hook` | In `create_react_agent`, trim or summarize before every LLM call without changing stored history |

## Pitfalls

- **No checkpointer means no memory.** Each `invoke` starts fresh, and interrupts raise an error.
- Forgetting `thread_id` with a checkpointer raises an error. Using the same id for different users mixes their conversations.
- `InMemorySaver` is lost when the process exits. Use a database saver in production (see [12](../12-production/README.md)).
- State must be serializable by the checkpointer serializer (JSON plus LangChain objects; pickle can be enabled as a fallback).
