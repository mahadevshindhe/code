# LangGraph: Notes and Runnable Examples

A step-by-step guide to [LangGraph](https://langchain-ai.github.io/langgraph/), the low-level framework for building **stateful, controllable, long-running** LLM applications and agents as graphs.

Every folder has a `README.md` (concepts, diagrams, pitfalls) and runnable `.py` examples. Each example checks its own output with `assert`s.

## Learning path

| # | Folder | You learn | Examples |
|---|--------|-----------|----------|
| 01 | [core-concepts](01-core-concepts/README.md) | State, nodes, edges, compile, invoke, config, I/O schemas | `hello_graph.py`, `sequence_and_config.py` |
| 02 | [state-and-reducers](02-state-and-reducers/README.md) | Reducers, `add_messages`, `MessagesState`, TypedDict / dataclass / Pydantic state | `reducers.py`, `state_schemas.py` |
| 03 | [control-flow](03-control-flow/README.md) | Conditional edges, loops, `Command`, recursion limit | `conditional_edges.py`, `command_goto.py` |
| 04 | [parallelism](04-parallelism/README.md) | Fan-out/fan-in, supersteps, map-reduce with `Send` | `fan_out_fan_in.py`, `map_reduce_send.py` |
| 05 | [persistence-memory](05-persistence-memory/README.md) | Checkpointers, threads, time travel, long-term `Store` | `checkpointer_threads.py`, `long_term_store.py` |
| 06 | [human-in-the-loop](06-human-in-the-loop/README.md) | `interrupt()`, `Command(resume=)`, breakpoints, editing state | `interrupt_approval.py`, `static_breakpoints.py` |
| 07 | [streaming](07-streaming/README.md) | `values` / `updates` / `messages` / `custom` / `debug` streams | `stream_modes.py` |
| 08 | [subgraphs](08-subgraphs/README.md) | Composing graphs, shared vs. mapped state, xray drawing | `subgraphs.py` |
| 09 | [agents-and-tools](09-agents-and-tools/README.md) | Tool calling, `ToolNode`, `tools_condition`, `create_react_agent`, `InjectedState` | `react_agent_from_scratch.py`, `prebuilt_agent.py` |
| 10 | [workflow-patterns](10-workflow-patterns/README.md) | Chaining, routing, parallelization, orchestrator-worker, evaluator-optimizer | 4 examples |
| 11 | [multi-agent](11-multi-agent/README.md) | Supervisor, network/swarm handoffs, hierarchical teams | `supervisor.py`, `handoff_swarm.py` |
| 12 | [production](12-production/README.md) | Retries, caching, async, durability, durable checkpointers, testing, deployment, observability | `retry_cache_async.py`, `test_graph_units.py` |

Labs in [`../labs`](../labs) apply these ideas to bigger notebooks.

## Folder structure

```text
notes/
├── README.md                  ← you are here
├── requirements.txt
├── common/llm.py              ← get_llm(): real ChatOpenAI or a scripted offline fake
├── 01-core-concepts/          ┐
├── 02-state-and-reducers/     │  no LLM needed
├── 03-control-flow/           │
├── 04-parallelism/            │
├── 05-persistence-memory/     │
├── 06-human-in-the-loop/      │
├── 08-subgraphs/              ┘
├── 07-streaming/              ┐
├── 09-agents-and-tools/       │  use get_llm(): offline by default,
├── 10-workflow-patterns/      │  real model when OPENAI_API_KEY is set
├── 11-multi-agent/            ┘
├── 12-production/
└── tests/test_all_examples.py ← runs every example
```

## Setup and running

```bash
cd notes
pip install -r requirements.txt

python 01-core-concepts/hello_graph.py   # run one example
pytest -q                                # run every example + unit tests (offline, about 1 min)

# optional: use a real model instead of the scripted fake
export OPENAI_API_KEY=sk-...             # PowerShell: $env:OPENAI_API_KEY="sk-..."
export OPENAI_MODEL=gpt-4o-mini          # optional
```

With a real model the LLM examples still run, but they skip their output asserts because real answers vary.

Tested with `langgraph 0.6.6`, `langchain-core 0.3`, Python 3.12.

## The mental model in one picture

```mermaid
flowchart LR
    subgraph Build["Build time"]
        S[State schema<br/>TypedDict + reducers] --> B[StateGraph builder]
        N[Nodes<br/>functions: state → update] --> B
        E[Edges<br/>normal · conditional · Send · Command] --> B
        B -->|compile| C[CompiledStateGraph<br/>a LangChain Runnable]
    end
    subgraph Run["Run time"]
        I([input + config<br/>thread_id]) --> C
        C -->|invoke / stream / ainvoke| P[Pregel runtime<br/>runs supersteps]
        P <-->|save / load each step| CP[(Checkpointer<br/>short-term memory)]
        P <-->|get / put| ST[(Store<br/>long-term memory)]
        P --> O([output / stream chunks / __interrupt__])
    end
```

## How a run executes (supersteps)

LangGraph runs on a **Pregel / bulk-synchronous-parallel** model. Each "tick" is a *superstep*:

```mermaid
sequenceDiagram
    participant R as Runtime
    participant N as Active nodes
    participant S as Channels (state)
    participant C as Checkpointer
    R->>S: write input
    loop each superstep until no node is triggered
        R->>N: run every triggered node IN PARALLEL, each on a state snapshot
        N-->>R: partial updates
        R->>S: apply updates through reducers (all at once, end of step)
        R->>C: save checkpoint (thread_id, checkpoint_id)
        R->>R: follow edges to decide the next triggered nodes
    end
    R-->>R: return final state (filtered by output schema)
```

Consequences you will meet again and again:

1. Nodes in the same superstep **don't see each other's writes**. They see them in the next step.
2. Two nodes writing the same key in one superstep **need a reducer**, or you get `InvalidUpdateError`.
3. A checkpoint is saved **per superstep**. That powers memory, human-in-the-loop, time travel and fault tolerance.
4. A loop with no exit stops at `recursion_limit` (default 25 supersteps) with `GraphRecursionError`.

## Cheat sheet

```python
from typing import Annotated, TypedDict
import operator
from langgraph.graph import StateGraph, START, END, MessagesState
from langgraph.types import Command, Send, interrupt, RetryPolicy, CachePolicy
from langgraph.checkpoint.memory import InMemorySaver
from langgraph.store.memory import InMemoryStore
from langgraph.prebuilt import ToolNode, tools_condition, create_react_agent

class State(TypedDict):
    items: Annotated[list, operator.add]   # reducer: append
    value: str                             # default: overwrite

b = StateGraph(State)
b.add_node("a", fn_a)                                  # node
b.add_edge(START, "a")                                 # fixed edge
b.add_conditional_edges("a", router, ["b", END])       # branch: router(state) -> name
b.add_conditional_edges("a", lambda s: [Send("w", x) for x in s["items"]], ["w"])  # map
b.add_edge(["w1", "w2"], "join")                       # wait for all
# in a node: return Command(update={...}, goto="b")     # update + jump
# in a node: answer = interrupt(payload)                # pause for a human
g = b.compile(checkpointer=InMemorySaver(), store=InMemoryStore())

cfg = {"configurable": {"thread_id": "1"}, "recursion_limit": 50}
g.invoke(inp, cfg); g.stream(inp, cfg, stream_mode="updates")
g.invoke(Command(resume=value), cfg)                   # resume after interrupt
g.get_state(cfg); g.get_state_history(cfg); g.update_state(cfg, {...})
g.get_graph().draw_mermaid()                           # diagram
```

## LangGraph versus the alternatives

| You need | Use |
|----------|-----|
| One LLM call, or a fixed prompt → parse chain | Plain LangChain (LCEL) or the provider SDK |
| A standard tool-calling agent, fast | `create_react_agent` (prebuilt, built on LangGraph) |
| Custom control flow, loops, branching, parallel steps | **LangGraph `StateGraph`** |
| Persistence, human approval, resume after a crash, time travel | **LangGraph + checkpointer** |
| Several cooperating agents | **LangGraph** (supervisor or swarm, see [11](11-multi-agent/README.md)) |
| Hosting, task queues, cron, a studio UI | LangGraph Platform / Server (see [12](12-production/README.md)) |
