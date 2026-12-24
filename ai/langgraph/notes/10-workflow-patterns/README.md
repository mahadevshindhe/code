# 10: Workflow Patterns

**Workflows** follow paths that you define in code. **Agents** choose their own path with tools (see [09](../09-agents-and-tools/README.md)). Start with the simplest workflow that works, and move to an agent only when the steps really can't be known ahead of time.

```mermaid
flowchart LR
    W1[Prompt chaining] --> W2[Routing] --> W3[Parallelization] --> W4[Orchestrator-worker] --> W5[Evaluator-optimizer] --> AG[Autonomous agent]
    style AG fill:#fde68a
```

*Left to right: more flexibility, but less predictable, harder to test, and more expensive.*

| Pattern | When | LangGraph primitive | Example |
|---------|------|---------------------|---------|
| Prompt chaining | Task splits into fixed sequential steps | `add_edge` chain, plus conditional gate | `prompt_chaining_with_gate.py` |
| Routing | Different inputs need different handling | Structured output + `add_conditional_edges` | `routing_structured_output.py` |
| Parallelization | Independent subtasks, or voting | Fan-out edges + reducer | [`04-parallelism`](../04-parallelism/README.md) |
| Orchestrator-worker | Subtasks are only known at runtime | Structured-output planner + `Send` | `orchestrator_worker.py` |
| Evaluator-optimizer | Clear quality criteria; iteration helps | Loop with a conditional edge and max attempts | `evaluator_optimizer.py` |

## 1. Prompt chaining with a gate

```mermaid
flowchart LR
    START((START)) --> generate["generate<br/>LLM: write joke"]
    generate --> gate{"gate()<br/>plain code check"}
    gate -->|pass| improve["improve<br/>LLM: add twist"]
    gate -->|fail| END((END))
    improve --> END
```

Gates are cheap, deterministic Python checks between LLM calls: length, format, contains X.

## 2. Routing

```mermaid
flowchart LR
    START((START)) --> classify["classify<br/>with_structured_output(Route)"]
    classify -->|billing| billing
    classify -->|technical| technical
    classify -->|general| general
    billing --> END((END))
    technical --> END
    general --> END
```

`Route(step: Literal[...])` keeps the router's answer valid. Each specialist can use its own prompt, model or tools. A cheap model for the router is often enough.

## 3. Orchestrator-worker

```mermaid
flowchart LR
    START((START)) --> O["orchestrator<br/>LLM → Plan{sections[]}"]
    O -->|"Send('worker', {section}) × N"| W1[worker 1]
    O --> W2[worker 2]
    O --> W3[worker N]
    W1 -->|"completed += "| S[synthesizer]
    W2 --> S
    W3 --> S
    S --> END((END))
```

How it differs from plain parallelization: the **LLM decides N** and the subtasks at runtime.

## 4. Evaluator-optimizer

```mermaid
flowchart LR
    START((START)) --> G["generate<br/>(uses feedback)"]
    G --> E["evaluate<br/>→ Grade{verdict, feedback}"]
    E -->|"fail AND attempts < MAX"| G
    E -->|"pass OR attempts ≥ MAX"| END((END))
```

Always **bound the loop** with an attempts counter in state. Don't depend on the LLM eventually passing.

## How the scripted examples work offline

`common/llm.py` returns a fake model that replays a script. For structured output, the script holds the JSON of the Pydantic model, for example `'{"step": "technical"}'`. Set `OPENAI_API_KEY` to use a real model. The asserts are skipped then because the output varies.

## Related labs

- [`../../labs/Implement Workflow Patterns with LangGraph.ipynb`](../../labs/) covers chaining, routing and parallelization with a real LLM.
- [`../../labs/Build LangGraph Design Patterns Orchestration Evaluation.ipynb`](../../labs/) covers orchestrator-worker and evaluation.
