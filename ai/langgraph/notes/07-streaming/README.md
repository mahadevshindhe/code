# 07: Streaming

LLM apps feel slow without streaming. LangGraph streams at several granularities through `graph.stream(...)` / `graph.astream(...)`.

| `stream_mode` | Each chunk is | Use for |
|---------------|---------------|---------|
| `"values"` | The **full state** after each superstep | Showing the current state |
| `"updates"` | `{node_name: update}`, only what changed | Progress UIs, logs |
| `"messages"` | `(message_chunk, metadata)` **LLM tokens** from any node | Chat typing effect |
| `"custom"` | Anything you send with `get_stream_writer()` | Progress bars, tool progress |
| `"debug"` | Detailed task and checkpoint events | Debugging |
| `["a", "b"]` | `(mode, chunk)` tuples | Several at once |

```mermaid
sequenceDiagram
    participant C as Client
    participant G as Graph
    participant N1 as tell_joke
    participant L as LLM
    participant N2 as rate
    C->>G: stream(input, stream_mode=[custom, messages, updates])
    G->>N1: run
    N1-->>C: ("custom", {progress: "calling LLM"})
    N1->>L: invoke
    L-->>C: ("messages", (token "Why", {langgraph_node: tell_joke}))
    L-->>C: ("messages", (token " did", ...)) ...
    N1-->>C: ("updates", {tell_joke: {joke}})
    G->>N2: run
    N2-->>C: ("updates", {rate: {rating}})
```

## Token streaming details

- `"messages"` mode captures tokens from **any LangChain chat model call inside a node**, even when the node calls `.invoke()` rather than `.stream()`. LangGraph hooks the callbacks.
- `metadata["langgraph_node"]` tells you which node produced the token, so you can filter: `if meta["langgraph_node"] == "agent"`.
- Tag a model to filter by tag: `llm.with_config(tags=["summary"])`, then check `meta["tags"]`.
- To hide a model from the stream, add the tag `"nostream"` (`langsmith:nostream` in some versions) with `.with_config(tags=[...])`.

## Custom data

```python
from langgraph.config import get_stream_writer

def node(state):
    writer = get_stream_writer()
    writer({"progress": 0.5})        # arrives as ("custom", {"progress": 0.5})
```

It also works inside tools. In async code on Python < 3.11, accept `writer: StreamWriter` as a node parameter instead.

## Subgraphs

`graph.stream(..., subgraphs=True)` yields `(namespace, chunk)`. The namespace, such as `("shared_sub:<task_id>",)`, says which subgraph emitted the chunk. See [08](../08-subgraphs/README.md).

## Event-level streaming

`graph.astream_events(input, version="v2")` streams every LangChain callback event (`on_chat_model_stream`, `on_tool_start`, and so on). It is lower level and more verbose. Prefer `stream_mode` unless you need non-LangGraph runnables' events.

## Run it

```bash
python 07-streaming/stream_modes.py   # offline the fake model streams word by word
```
