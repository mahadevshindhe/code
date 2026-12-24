# 03: Control Flow

Three ways to decide what runs next:

| Mechanism | Decides | Lives in | Best for |
|-----------|---------|----------|----------|
| `add_edge(a, b)` | Always `b` | Graph definition | Fixed pipelines |
| `add_conditional_edges(a, router)` | `router(state)` returns a node name, a list of names, or `Send`s | A separate router function | Branching and loops based on state |
| `Command(goto=..., update=...)` | The node itself | Node return value | Update **and** route in one place; multi-agent handoffs |

## Conditional edges and loops (`conditional_edges.py`)

This example runs the Collatz sequence: branch on even/odd, then loop until the number reaches 1.

```mermaid
flowchart TD
    START((START)) --> classify
    classify -->|route_kind = even| even["even<br/>n = n / 2"]
    classify -->|route_kind = odd| odd["odd<br/>n = 3n + 1"]
    even --> count["count<br/>attempts += 1"]
    odd --> count
    count -->|n != 1| classify
    count -->|n == 1| END((END))
```

```python
builder.add_conditional_edges("classify", route_kind)                 # returns node name
builder.add_conditional_edges("classify", route_kind, {"even": "even", "odd": "odd"})  # label → node
builder.add_conditional_edges("count", should_continue, ["classify", END])            # list = possible targets
```

Pass a `path_map` (dict or list) **or** annotate the router's return type as `Literal[...]`. Without either, LangGraph can still run the graph but cannot draw the branch targets.

## Command (`command_goto.py`)

```mermaid
flowchart LR
    START((START)) --> review
    review -.->|"Command(goto=approve)<br/>amount ≤ 1000"| approve
    review -.->|"Command(goto=reject)<br/>amount > 1000"| reject
    approve --> END((END))
    reject --> END
```

```python
def review(state) -> Command[Literal["approve", "reject"]]:
    return Command(update={"decision": "auto"}, goto="approve")
```

- The `Command[Literal[...]]` return annotation is **required for drawing** and validation of targets.
- `goto` may be a node name, a list of names, or `Send` objects.
- `Command(graph=Command.PARENT, goto=...)` jumps out of a subgraph into its parent. This is how agent handoffs work (see [11](../11-multi-agent/README.md)).
- `Command(resume=...)` is the *input* form used to resume an interrupt (see [06](../06-human-in-the-loop/README.md)).

**Conditional edge or Command?** Use a conditional edge when routing is a pure function of state and you want the graph shape to be obvious. Use `Command` when the node computes something and routing depends on it, or when you are inside a tool or subgraph.

## Loops and the recursion limit

```mermaid
flowchart LR
    forever -->|"Command(goto=forever)"| forever
    forever -.->|"after recursion_limit supersteps"| ERR[["GraphRecursionError"]]
```

- Default limit: **25 supersteps**. Override per run: `graph.invoke(inp, {"recursion_limit": 100})`.
- Always give a loop a **real exit condition** (a max-attempts counter in state). Treat `recursion_limit` as a safety net, not as control flow.
- To end gracefully near the limit, read `config["metadata"]["langgraph_step"]` (or use `RemainingSteps` in prebuilt agents) and route to `END`.

## Pitfalls

- A router returning a name that isn't in the `path_map` (or isn't a node) fails at runtime.
- When a node has **both** a static edge and a `Command(goto=...)`, **both** targets run. Don't mix them on the same node unless you mean it.
