# Implement Workflow Patterns with LangGraph: Architecture

Reference for [Implement Workflow Patterns with LangGraph.ipynb](Implement%20Workflow%20Patterns%20with%20LangGraph.ipynb).

The notebook builds four separate LangGraph `StateGraph`s on one shared LLM client. Each graph shows one workflow pattern.

| # | Pattern | Use case | State type | LLM calls per run |
|---|---------|----------|------------|-------------------|
| 1 | Prompt chaining (sequential) | Job application assistant | `ChainState` | 2 |
| 2 | Routing (LLM classifier) | Summarize or translate | `RouterState` | 2 |
| 3 | Parallelization (fan-out/fan-in) | Multilingual translator | `State` | 3 (in parallel) |
| 4 | Routing (exercise) | Ride / restaurant / grocery assistant | `RouterState` | 2 |

## System context

```mermaid
flowchart LR
    U([User input dict]) --> G[Compiled LangGraph app<br/>app.invoke]
    G -->|llm.invoke / bind_tools| L[ChatOpenAI<br/>model: gpt-6-luna<br/>httpx client, verify=False]
    L -->|HTTPS| O[(OpenAI-compatible API)]
    G --> R([Final state dict])
    G -.->|get_graph().draw_png| V[Graph PNG<br/>pygraphviz]
```

All nodes are plain Python functions with the signature `node(state) -> dict`. LangGraph merges each returned dict into the shared state.

## 1. Prompt chaining: job application assistant

```mermaid
flowchart LR
    S((START)) --> A[generate_resume_summary<br/>reads job_description<br/>writes resume_summary]
    A --> B[generate_cover_letter<br/>reads resume_summary + job_description<br/>writes cover_letter]
    B --> E((END))
```

- **State:** `ChainState { job_description, resume_summary, cover_letter }`
- **Wiring:** `set_entry_point`, `add_edge`, `set_finish_point`
- Each step's output is the next step's input. Nodes return `{**state, key: value}`.

## 2. Routing: summarize or translate

```mermaid
flowchart LR
    S((START)) --> R[router_node<br/>llm.bind_tools Router<br/>writes task_type]
    R -->|router returns task_type| D{task_type?}
    D -->|summarize| SU[summarize_node<br/>writes output]
    D -->|translate| TR[translate_node<br/>to French, writes output]
    SU --> E((END))
    TR --> E
```

- **State:** `RouterState { user_input, task_type, output }`
- **Classifier:** the Pydantic `Router` model with `role: Literal["summarize", "translate"]` is bound as a tool, and the node reads `response.tool_calls[0]['args']['role']`.
- **Wiring:** `add_conditional_edges("router", router, {label: node})`. The `router` function returns `state['task_type']`.

## 3. Parallelization: multilingual translator

```mermaid
flowchart LR
    S((START)) --> F[translate_french<br/>writes french]
    S --> SP[translate_spanish<br/>writes spanish]
    S --> J[translate_japanese<br/>writes japanese]
    F --> A[aggregator<br/>writes combined_output]
    SP --> A
    J --> A
    A --> E((END))
```

- **State:** `State { text, french, spanish, japanese, combined_output }`
- **Fan-out:** three `add_edge(START, ...)` edges, so the translators run in the same superstep.
- **Fan-in:** `aggregator` runs once all three branches have finished. Each branch writes a different key, so no reducer is needed.
- Nodes return only the keys they change (`{"french": ...}`), not `{**state, ...}`.

## 4. Exercise: multi-agent service router

```mermaid
flowchart LR
    S((START)) --> R[router_node<br/>llm.bind_tools Router<br/>role: str]
    R --> D{task_type?}
    D -->|ride_hailing_call| RH[ride_hailing_node]
    D -->|restaurant_order| RO[restaurant_order_node]
    D -->|groceries| GR[groceries_node]
    D -->|default_handler| DH[default_handler_node]
    RH --> E((END))
    RO --> E
    GR --> E
    DH --> E
```

- This uses the same `RouterState` and the same pattern as section 2, with four handler nodes.
- **Fallback:** if the LLM returns no tool call, `router_node` sets `task_type = "default_handler"`.
- `default_handler` is not declared as a finish point. The graph still ends there because the node has no outgoing edge.

## Pattern comparison

| | Chaining | Routing | Parallelization |
|---|---|---|---|
| Control flow | Fixed, sequential | One branch chosen at runtime | All branches, concurrent |
| LangGraph primitive | `add_edge` | `add_conditional_edges` | Several edges from one node, then a join |
| Latency | Sum of steps | Classifier + one handler | Slowest branch + aggregator |
| Choose when | Each step needs the previous output | Inputs need different specialists | Subtasks are independent |
