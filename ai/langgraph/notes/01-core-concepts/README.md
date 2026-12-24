# 01: Core Concepts

A LangGraph app has three parts: **State** (shared data), **Nodes** (work), and **Edges** (what runs next). You describe them on a `StateGraph` builder and then `compile()` it into a runnable graph.

```mermaid
flowchart LR
    START((START)) --> greet["greet<br/>writes greeting"]
    greet --> shout["shout<br/>reads greeting, writes shout"]
    shout --> END((END))
```

## The building blocks

| Concept | What it is | API |
|---------|-----------|-----|
| **State** | A schema (TypedDict, dataclass or Pydantic) that every node reads and writes | `StateGraph(State)` |
| **Node** | A function `(state) -> dict` that returns a **partial update** | `add_node("name", fn)` or `add_node(fn)` |
| **Edge** | A fixed transition | `add_edge("a", "b")` |
| **Conditional edge** | A function picks the next node at runtime | `add_conditional_edges("a", router)` (see [03](../03-control-flow/README.md)) |
| `START` / `END` | Virtual entry and exit nodes | `add_edge(START, "a")`, `add_edge("b", END)` |
| **Compile** | Validates the graph (no orphan nodes and so on) and attaches a checkpointer, store, interrupts and cache | `builder.compile(...)` |
| **Compiled graph** | A LangChain `Runnable` | `.invoke`, `.stream`, `.ainvoke`, `.astream`, `.batch` |

## The node contract

```mermaid
flowchart LR
    S[Current state snapshot] -->|argument| F["node(state, config?, runtime?)"]
    F -->|"returns {only changed keys}"| R[Reducers merge update]
    R --> S2[New state]
```

- Return **only the keys you change**. Do not return `{**state, ...}`: with reducers that re-appends lists (see [02](../02-state-and-reducers/README.md)).
- A node may also return `None` (no update) or a `Command` (update and jump, see [03](../03-control-flow/README.md)).
- Optional extra parameters LangGraph injects by name: `config: RunnableConfig`; in newer versions also `runtime: Runtime[Context]`.
- A node can be any runnable, **including another compiled graph** (see [08](../08-subgraphs/README.md)).

## Configuration and schemas (`sequence_and_config.py`)

```mermaid
flowchart LR
    IN["Input schema<br/>{text}"] --> split["split<br/>writes private words"]
    split --> join["join<br/>reads config separator"]
    join --> OUT["Output schema<br/>{result}"]
    CFG[["config.configurable.separator"]] -.-> join
```

- `input_schema` / `output_schema` limit what callers send and receive. Internal keys stay private.
- **Config vs. state:** state is data that changes during the run. `config["configurable"]` carries per-run settings (model name, user id, `thread_id`) that nodes read but do not write.
- `builder.add_sequence([f1, f2, f3])` adds the nodes and chains them in order.
- The builder methods return the builder, so you can chain them: `StateGraph(S).add_node(f).add_edge(START, "f").compile()`.

## Visualizing

```python
print(graph.get_graph().draw_mermaid())       # Mermaid text (paste into a .md file)
graph.get_graph().draw_mermaid_png()          # PNG bytes (uses the mermaid.ink web API)
graph.get_graph(xray=True)                    # expand subgraphs
```

## Run it

```bash
python 01-core-concepts/hello_graph.py
python 01-core-concepts/sequence_and_config.py
```

## Pitfalls

- A node name can't equal a state key, and `START` / `END` are reserved.
- Every node must be reachable, and at least one path must reach `END` (or end naturally when no edges remain).
- Graphs are **immutable after compile**. To change one, rebuild it from the builder.
