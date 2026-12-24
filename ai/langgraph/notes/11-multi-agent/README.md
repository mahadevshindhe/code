# 11: Multi-Agent Systems

Split work across several agents when one agent has **too many tools**, the **context grows too large**, or the work needs **specialists** (different prompts, models or tools). Each agent is a node, often a subgraph, and agents pass control to each other.

## Architectures

```mermaid
flowchart TB
    subgraph SUP["Supervisor"]
        S((supervisor)) <--> A1[agent A]
        S <--> A2[agent B]
        S <--> A3[agent C]
    end
    subgraph NET["Network / swarm"]
        B1[agent A] <--> B2[agent B]
        B2 <--> B3[agent C]
        B1 <--> B3
    end
    subgraph HIER["Hierarchical"]
        T((top supervisor)) <--> TS1((team 1 supervisor))
        T <--> TS2((team 2 supervisor))
        TS1 <--> C1[agent]
        TS1 <--> C2[agent]
        TS2 <--> C3[agent]
    end
```

| Architecture | Who decides next | Pros | Cons |
|--------------|------------------|------|------|
| **Supervisor** | Central LLM router | Easy to reason about and debug | Supervisor is a bottleneck; extra LLM call per hop |
| **Network / swarm** | Each agent, through handoff tools | Fewer hops; agents keep control as long as needed | Harder to predict; risk of ping-pong |
| **Hierarchical** | Supervisors of supervisors | Scales to many agents | More layers and latency |
| **Supervisor (tool-calling)** | Agents exposed as **tools** of one ReAct agent | Simplest; reuses the agent loop | Sub-agents see only the tool arguments, not the history |

## Supervisor (`supervisor.py`)

```mermaid
sequenceDiagram
    participant U as User
    participant S as supervisor
    participant R as researcher
    participant W as writer
    U->>S: request
    S->>S: structured output → Next(next="researcher")
    S->>R: Command(goto="researcher")
    R->>S: Command(update=AIMessage(name="researcher"), goto="supervisor")
    S->>W: Next(next="writer")
    W->>S: Command(update=AIMessage(name="writer"), goto="supervisor")
    S->>U: Next(next="FINISH") → END
```

- Workers tag messages with `name=` so the supervisor knows who said what.
- The prebuilt `langgraph-supervisor` package (`create_supervisor([agents], model=...)`) produces the same shape.

## Handoffs and swarm (`handoff_swarm.py`)

```mermaid
flowchart LR
    START((START)) --> FA
    subgraph FA["flight_agent (ReAct subgraph)"]
        fa_llm[LLM] --> fa_tools["tools:<br/>transfer_to_hotel_agent"]
    end
    subgraph HA["hotel_agent (ReAct subgraph)"]
        ha_llm[LLM] --> ha_tools["tools:<br/>lookup_hotel, transfer_to_flight_agent"]
    end
    fa_tools -.->|"Command(goto='hotel_agent',<br/>graph=Command.PARENT)"| HA
    ha_tools -.->|"Command(goto='flight_agent',<br/>graph=Command.PARENT)"| FA
```

A **handoff tool** returns:

```python
Command(
    goto="hotel_agent",            # destination agent (a node in the PARENT graph)
    graph=Command.PARENT,          # leave the current agent subgraph
    update={"messages": state["messages"] + [ToolMessage(..., tool_call_id=...)]},
)
```

**Why `state["messages"] + [...]`:** the parent must receive the `AIMessage` that made the handoff tool call along with its `ToolMessage`. Otherwise the history has a tool result with no matching call, and real model APIs reject it. The example asserts this order.

The prebuilt `langgraph-swarm` package (`create_swarm`, `create_handoff_tool`) also tracks the **active agent**, so the next user turn goes back to whoever was talking.

## Designing the shared state

| Choice | Effect |
|--------|--------|
| All agents share `messages` | Full context everywhere; context grows fast |
| Each agent has private state; hand over only a summary | Lean context; needs explicit mapping (see [08](../08-subgraphs/README.md) option B) |
| Pass a task description in handoff tool args | Next agent gets a focused instruction |

## Pitfalls

- Handoff ping-pong: put a turn counter in state or rely on `recursion_limit`.
- Give each agent a **distinct `name`**, which is the node name the handoffs target.
- With `Command.PARENT`, the parent schema needs a **reducer** for each key you update (`messages` has `add_messages`).
