# 08: Subgraphs

A compiled graph is a runnable, so it can be a **node in another graph**. Use subgraphs for reusable components, for separate teams owning separate parts, and for multi-agent systems where each agent is a graph.

```mermaid
flowchart TB
    START((START)) --> PS[parent_start]
    PS --> A
    subgraph A["shared_sub (added directly, shares key text)"]
        SS[sub_step]
    end
    A --> B
    subgraph B["call_research (invoked inside a node, own schema)"]
        R[research]
    end
    B --> END((END))
```

## Two ways to connect

| | A) Add compiled graph as node | B) Invoke inside a node function |
|-|-------------------------------|----------------------------------|
| Code | `builder.add_node("sub", sub_graph)` | `def n(s): r = sub.invoke(map_in(s)); return map_out(r)` |
| Schemas | Must **share at least one key** | Completely independent |
| Data flow | Shared keys flow in and out automatically; subgraph-only keys stay private | You map keys explicitly |
| Use when | Subgraph naturally uses the parent's keys (e.g. `messages`) | Different shape: a private research agent, a translator |

```mermaid
flowchart LR
    subgraph PAR["ParentState"]
        P1[log]
        P2[text]
        P3[question]
        P4[answer]
    end
    subgraph SUB["SubState (A)"]
        S1[text]
        S2[sub_private]
    end
    subgraph RES["ResearchState (B)"]
        R1[query]
        R2[findings]
    end
    P2 <-->|shared key| S1
    P3 -->|map in| R1
    R2 -->|map out| P4
```

## Persistence with subgraphs

- Give **only the parent** a checkpointer. It propagates to subgraphs automatically.
- `sub_builder.compile(checkpointer=True)` gives the subgraph its own persistent memory across calls (useful for agents that keep their own history).
- Interrupts inside subgraphs work. Resume through the parent with `Command(resume=...)`.
- Inspect subgraph state: `graph.get_state(cfg, subgraphs=True)`.

## Streaming and drawing

```python
for namespace, chunk in graph.stream(inp, stream_mode="updates", subgraphs=True):
    print(namespace, chunk)          # () = root, ("shared_sub:<id>",) = inside the subgraph

graph.get_graph(xray=True).draw_mermaid()   # expands subgraph internals
```

## Navigating from a subgraph to the parent

```python
return Command(goto="other_parent_node", graph=Command.PARENT, update={...})
```

This is the basis of multi-agent handoffs (see [11](../11-multi-agent/README.md)). Keys updated this way must have a **reducer in the parent** schema.

## Pitfalls

- **Duplicate lists:** if a shared key has an `operator.add` reducer in *both* graphs, the subgraph returns its whole accumulated list and the parent appends it **again**. Either don't share reducer keys (use mapping, option B), or use `add_messages`, which deduplicates by message id.
- Subgraph-only keys are **invisible** to the parent result. Map them out explicitly if you need them.
