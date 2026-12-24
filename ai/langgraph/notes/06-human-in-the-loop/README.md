# 06: Human-in-the-Loop

Pause a graph, show something to a person, and continue with their input, minutes or days later. This needs a **checkpointer** because the paused state must be saved.

| Tool | Where | Use for |
|------|-------|---------|
| `interrupt(payload)` | Inside a node or tool (dynamic) | Approvals, edits, asking questions, validation loops |
| `Command(resume=value)` | As graph input | Delivering the human's answer |
| `interrupt_before` / `interrupt_after` | `compile()` or `invoke()` (static) | Debugging and stepping through a graph |
| `update_state` | Outside the graph | Editing state while paused |

## Approve / edit / reject (`interrupt_approval.py`)

```mermaid
flowchart LR
    START((START)) --> propose
    propose --> HR["human_review<br/>interrupt(...)"]
    HR -.->|"resume {approved: true, edited}"| execute
    HR -.->|"resume {approved: false}"| cancel
    execute --> END((END))
    cancel --> END
```

```mermaid
sequenceDiagram
    participant App
    participant Graph
    participant CP as Checkpointer
    participant Human
    App->>Graph: invoke({action}, thread_id=review-1)
    Graph->>Graph: propose
    Graph->>Graph: human_review → interrupt(payload)
    Graph->>CP: save state, next=(human_review,)
    Graph-->>App: {..., "__interrupt__": [Interrupt(value=payload)]}
    App->>Human: show payload (UI, Slack, email...)
    Human-->>App: approve + edit
    App->>Graph: invoke(Command(resume={...}), thread_id=review-1)
    Graph->>CP: load state
    Graph->>Graph: RE-RUN human_review from the top; interrupt() now returns the resume value
    Graph->>Graph: execute
    Graph-->>App: final state
```

### The key rule: resume re-runs the node

When you resume, the **whole node runs again from its first line**. `interrupt()` returns the resume value instead of pausing. So:

- Code **before** `interrupt()` must be **idempotent**: no side effects, or side effects that are safe to repeat. Put the API call in the node *after* the review.
- With several `interrupt()` calls in one node, resume values are matched **by call order**. Keep that order deterministic: no conditional interrupts that move around.
- Don't wrap `interrupt()` in a bare `try/except Exception`. It works by raising `GraphInterrupt`.

### Patterns

| Pattern | Sketch |
|---------|--------|
| Approve or reject | `return Command(goto="do" if interrupt(x) else "skip")` |
| Edit state | `edited = interrupt({"draft": d}); return {"draft": edited}` |
| Review a tool call | Call `interrupt()` inside the tool, before the side effect (see `09-agents-and-tools/prebuilt_agent.py`) |
| Validate input | `while not valid(ans): ans = interrupt("try again: ...")` |
| Several interrupts in parallel | Resume with `Command(resume={interrupt_id: value, ...})` |

## Static breakpoints (`static_breakpoints.py`)

```mermaid
flowchart LR
    START((START)) --> write
    write -->|"⏸ interrupt_before=['send']"| send
    send --> END((END))
    U[["update_state(cfg, fixed draft)"]] -.-> send
```

```python
graph = builder.compile(checkpointer=..., interrupt_before=["send"])
graph.invoke(inp, cfg)                    # stops before "send"
graph.update_state(cfg, {"draft": fix})   # optionally edit
graph.invoke(None, cfg)                   # continue
```

Static breakpoints are mainly for debugging. For product approval flows, prefer `interrupt()`: it can carry a payload, choose a branch from the answer, and live inside tools.

## Pitfalls

- No checkpointer means interrupts don't work.
- Resuming with a **different `thread_id`** starts a new run instead of resuming.
- `invoke()` returns normally when paused. Check `"__interrupt__" in result` or `graph.get_state(cfg).next`.
