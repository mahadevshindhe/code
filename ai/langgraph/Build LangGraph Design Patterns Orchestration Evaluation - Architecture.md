# Build LangGraph Design Patterns (Orchestration & Evaluation): Architecture

Reference for [Build LangGraph Design Patterns Orchestration Evaluation.ipynb](Build%20LangGraph%20Design%20Patterns%20Orchestration%20Evaluation.ipynb).

The notebook builds two LangGraph workflows on one shared `ChatOpenAI` instance (`gpt-6-luna`, `temperature=0.7`). Every LLM step is an LCEL pipe: `ChatPromptTemplate | llm`, or `| llm.with_structured_output(Model)`.

| # | Pattern | Use case | Graph variable | Key LangGraph feature |
|---|---------|----------|----------------|-----------------------|
| 1 | Orchestrator-worker | Meal plan to per-dish chef guides | `orchestrator_worker` | `Send` API + `operator.add` reducer |
| 2 | Reflection (evaluator-optimizer) | Investment plan matched to a risk grade | `optimizer_workflow` | Conditional loop edge with an iteration cap |

## System context

```mermaid
flowchart LR
    U([User input]) --> G[Compiled LangGraph workflow]
    G --> P["LCEL pipes<br/>ChatPromptTemplate #124; llm"]
    P --> L[ChatOpenAI<br/>gpt-6-luna, temp 0.7]
    L -->|HTTPS| O[(OpenAI-compatible API)]
    P -.->|with_structured_output| M[Pydantic models<br/>Dishes / Feedback]
    G --> R([Final state])
    G -.->|draw_mermaid_png| V[Graph PNG]
```

## 1. Orchestrator-worker: meal planner

```mermaid
flowchart LR
    S((START)) --> O[orchestrator<br/>planner_pipe -> Dishes<br/>writes sections]
    O -.->|assign_workers<br/>Send per Dish| W1[chef_worker<br/>dish 1]
    O -.-> W2[chef_worker<br/>dish 2]
    O -.-> WN[chef_worker<br/>dish N]
    W1 -->|"completed_menu +="| SY[synthesizer<br/>join with ---<br/>writes final_meal_guide]
    W2 --> SY
    WN --> SY
    SY --> E((END))
```

**Components**

| Component | Type | Role |
|-----------|------|------|
| `Dish { name, ingredients, location }` / `Dishes { sections }` | Pydantic | Structured planner output |
| `planner_pipe` | `dish_prompt \| llm.with_structured_output(Dishes)` | Splits the meal string into dishes |
| `chef_pipe` | `chef_prompt \| llm` | Writes a cooking walkthrough in the persona of a chef from `location` |
| `assign_workers` | Conditional-edge function | Returns `[Send("chef_worker", {"section": s}) ...]` |
| `synthesizer` | Pure Python | Joins worker outputs. No LLM call |

**State**

```mermaid
classDiagram
    class State {
        meals: str
        sections: List~Dish~
        completed_menu: List~str~ (operator.add)
        final_meal_guide: str
    }
    class WorkerState {
        section: Dish
        completed_menu: list (operator.add)
    }
    State ..> WorkerState : Send() creates one per Dish
```

- The number of workers is decided at **runtime** by the orchestrator's output, unlike the fixed fan-out in static parallelization.
- Parallel workers all write `completed_menu`. The `operator.add` reducer concatenates their lists instead of overwriting.

## 2. Reflection: investment plan optimizer

```mermaid
flowchart LR
    S((START)) --> T[determine_target_grade<br/>grade_pipe<br/>writes target_grade]
    T --> G[investment_plan_generator<br/>writes investment_plan]
    G --> EV[evaluate_plan<br/>buffett_evaluator_pipe -> Feedback<br/>writes grade, feedback, n+1]
    EV --> D{route_investment}
    D -->|Accepted<br/>grade == target_grade<br/>or n > 5| E((END))
    D -->|Rejected + Feedback| G
```

**Generator persona switch**

```mermaid
flowchart TD
    G[investment_plan_generator] --> Q{state.feedback present?}
    Q -->|No: first pass| CW[cathie_wood_pipe<br/>bold, innovation-driven plan]
    Q -->|Yes: retry| RD[ray_dalio_pipe<br/>adapts using grade + feedback]
```

**Components**

| Component | Persona / type | Output |
|-----------|----------------|--------|
| `grade_pipe` | Investment advisor | One of 5 risk grades (`target_grade`) |
| `cathie_wood_pipe` | Growth-focused generator | First `investment_plan` |
| `ray_dalio_pipe` | Adaptive, feedback-aware generator | Revised `investment_plan` |
| `buffett_evaluator_pipe` | Value-investing critic, structured `Feedback` | `grade` + `feedback` |
| `route_investment` | Pure Python router | `"Accepted"` or `"Rejected + Feedback"` |

**State:** `State { investor_profile, target_grade, investment_plan, grade, feedback, n }`. The grades are `Literal["ultra-conservative", "conservative", "moderate", "aggressive", "high risk"]`.

- **Loop exit:** the evaluator's grade matches the target, or `n > 5`. In the worst case that is 6 generate/evaluate rounds, about 13 LLM calls in total.
- The generator and evaluator are different personas on purpose, so the critique is not the generator grading its own work.

## Pattern comparison

| | Orchestrator-worker | Reflection |
|---|---|---|
| Shape | Fan-out/fan-in (DAG) | Cycle |
| Branching decided by | Planner LLM output (number of dishes) | Evaluator LLM output (grade) |
| LangGraph primitive | `Send` + reducer on a shared key | `add_conditional_edges` that point back to an earlier node |
| Ends when | All workers finish | Target met or iteration cap reached |
| Choose when | Subtasks are unknown until runtime | Output quality must meet a check |
