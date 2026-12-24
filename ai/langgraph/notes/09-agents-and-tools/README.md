# 09: Agents and Tools

An **agent** is an LLM in a loop: it decides to call tools, sees their results, and repeats until it can answer. In LangGraph that is a two-node cycle.

```mermaid
flowchart LR
    START((START)) --> agent["agent<br/>llm.bind_tools(tools).invoke(messages)"]
    agent -->|"tools_condition:<br/>last AIMessage has tool_calls"| tools["tools<br/>ToolNode(tools)"]
    agent -->|no tool_calls| END((END))
    tools -->|ToolMessage results| agent
```

## Message flow of one run (`react_agent_from_scratch.py`)

```mermaid
sequenceDiagram
    participant U as User
    participant A as agent node (LLM)
    participant T as tools node
    U->>A: HumanMessage("What is 6 times 7?")
    A->>A: AIMessage(tool_calls=[multiply(a=6,b=7), id=call_1])
    A->>T: tools_condition → "tools"
    T->>T: run multiply → ToolMessage("42", tool_call_id=call_1)
    T->>A: edge tools → agent
    A->>U: AIMessage("6 x 7 = 42") · no tool_calls → END
```

## Pieces

| Piece | Role |
|-------|------|
| `@tool` | Turns a function into a tool. **The docstring and type hints become the schema the LLM sees.** Write them carefully. |
| `llm.bind_tools(tools)` | Sends the tool schemas with every model call |
| `ToolNode(tools)` | Executes **every** tool call in the last `AIMessage` (in parallel) and returns `ToolMessage`s. Catches tool errors and returns them as messages by default (`handle_tool_errors=True`). |
| `tools_condition` | Router: `"tools"` if the last message has `tool_calls`, else `END` |
| `MessagesState` | State with `messages` and the `add_messages` reducer |

## Prebuilt agent (`prebuilt_agent.py`)

```python
from langgraph.prebuilt import create_react_agent
agent = create_react_agent(model, tools, prompt="...", checkpointer=InMemorySaver())
```

Useful options:

| Option | Purpose |
|--------|---------|
| `prompt` | System prompt (string, `SystemMessage`, or a callable of state) |
| `response_format=Schema` | Extra final step that returns `structured_response` |
| `pre_model_hook` / `post_model_hook` | Trim or summarize history before the LLM; add guardrails or HITL after it |
| `state_schema` | Extend state with your own keys |
| `checkpointer`, `store` | Memory |
| `name` | Required when used as a node in multi-agent graphs |

> In LangGraph 1.x, `create_react_agent` moves to `langchain.agents.create_agent` (with middleware). The concepts are the same.

## Tools that reach outside their arguments

```mermaid
flowchart LR
    LLM["LLM sees only: destination"] --> TC["tool call args"]
    TC --> TOOL["tool function"]
    IS[["InjectedState<br/>(graph state)"]] -.->|hidden from LLM| TOOL
    ID[["InjectedToolCallId"]] -.-> TOOL
    STO[["InjectedStore / get_store()"]] -.-> TOOL
    CFG[["RunnableConfig"]] -.-> TOOL
    TOOL -->|"str / ToolMessage / Command(update=...)"| OUT[state]
```

- `Annotated[dict, InjectedState]`: reads graph state, such as the user id or the messages.
- `InjectedToolCallId`: needed when the tool returns a `Command` that must include a `ToolMessage`.
- A tool can **return `Command(update={...})`** to write to graph state directly, or `Command(goto=..., graph=Command.PARENT)` to hand off.
- `interrupt()` inside a tool gives human approval for that one action (`book_flight` in the example).

## Structured output vs. tool calling

| Need | Use |
|------|-----|
| The LLM must return data of a fixed shape (classification, extraction) | `llm.with_structured_output(PydanticModel)` |
| The LLM decides whether and which action to take | `bind_tools` and a tool loop |
| An agent that also returns a typed final answer | `create_react_agent(..., response_format=Model)` |

## Pitfalls

- Every `AIMessage.tool_calls[i].id` must be answered by a `ToolMessage` with the same `tool_call_id` before the next LLM call, or the provider rejects the history. Take care when trimming history or handing off between agents.
- Unbounded loops: set `recursion_limit` and keep the toolset small and focused.
- Tools must be **deterministic about side effects** when combined with interrupts, because the tool re-runs on resume.
