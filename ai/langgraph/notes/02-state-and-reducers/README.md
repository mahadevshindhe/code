# 02: State and Reducers

State is a set of **channels**, one per key. Each channel has a **reducer** that decides how a node's update merges with the current value.

```mermaid
flowchart LR
    OLD["current value"] --> RED{"reducer(old, new)"}
    UPD["node returns {key: new}"] --> RED
    RED --> NEW["next value"]
```

## Reducer types

| Declaration | Behavior | Example: `old=[1]`, `new=[2]` |
|-------------|----------|---------------------------|
| `key: list` | **Overwrite** (last write wins) | `[2]` |
| `key: Annotated[list, operator.add]` | Concatenate | `[1, 2]` |
| `key: Annotated[int, operator.add]` | Sum | `old + new` |
| `key: Annotated[int, keep_max]` | Custom `(old, new) -> value` | `max(old, new)` |
| `messages: Annotated[list, add_messages]` | Append, **replace by message id**, delete with `RemoveMessage` | see below |

```mermaid
sequenceDiagram
    participant In as Input
    participant A as node a
    participant B as node b
    participant S as State
    In->>S: status=init, log=[start], total=1, best=0
    A->>S: status=a, log=[a ran], total=5, best=7
    Note over S: status=a · log=[start, a ran] · total=6 · best=7
    B->>S: status=b, log=[b ran], total=10, best=3
    Note over S: status=b · log=[start, a ran, b ran] · total=16 · best=7
```

Graph **input** goes through reducers too: `log=["start"]` was appended to, not replaced.

## Messages and `add_messages`

`MessagesState` is a ready-made state: `{"messages": Annotated[list[AnyMessage], add_messages]}`. Extend it to add keys:

```python
class State(MessagesState):
    summary: str
```

`add_messages` does more than append:

```mermaid
flowchart TD
    U[update messages] --> Q{message id already in state?}
    Q -->|no| APP[append]
    Q -->|yes| REP[replace in place]
    U --> RM{RemoveMessage id?}
    RM -->|yes| DEL[delete that message]
    U --> CONV["tuples / dicts / strings are<br/>converted to Message objects"]
```

Use it to edit messages (same id), trim history (`RemoveMessage`), and accept `("user", "hi")` shorthand input.

## Choosing a schema type (`state_schemas.py`)

| Type | Access in node | Defaults | Validation | Use when |
|------|----------------|----------|------------|----------|
| `TypedDict` | `state["k"]` | no | no | Default choice. Fast and simple. |
| `@dataclass` | `state.k` | yes | no | You want default values. |
| Pydantic `BaseModel` | `state.k` | yes | **yes**, on graph input | You need runtime validation at the boundary. |

Nodes always **return dicts**, whatever the schema type. Pydantic validates the graph's input; node outputs are not re-validated in the same way, so don't rely on it inside the graph.

## Multiple schemas

```mermaid
flowchart LR
    I["InputState<br/>(what callers send)"] --> G["OverallState<br/>(internal: all keys)"]
    G --> O["OutputState<br/>(what callers get)"]
    G -.-> P["PrivateState<br/>(node-to-node only)"]
```

`StateGraph(Overall, input_schema=In, output_schema=Out)`. A node can also declare a *private* TypedDict as its input annotation to pass data that is not part of the overall state.

## Pitfalls

- **Returning `{**state, ...}` from a node with `operator.add` keys duplicates the lists.** Return only the changed keys.
- Two parallel nodes writing a key **without** a reducer raises `InvalidUpdateError` (see [04](../04-parallelism/README.md)).
- A reducer must be **pure and order-insensitive** if parallel writers feed it: parallel write order is not guaranteed.
- To reset a reducer key you need a custom reducer that understands a sentinel, because `operator.add` can only grow.
