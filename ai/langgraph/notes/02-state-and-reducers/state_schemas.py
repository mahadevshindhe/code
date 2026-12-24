"""02 - Three ways to declare state: TypedDict, dataclass (defaults), Pydantic (runtime validation)."""
from dataclasses import dataclass, field

from pydantic import BaseModel, field_validator
from langgraph.graph import START, StateGraph


@dataclass
class DCState:
    query: str
    hits: list[str] = field(default_factory=list)  # defaults: callers may omit keys


class PState(BaseModel):
    age: int

    @field_validator("age")
    @classmethod
    def non_negative(cls, v: int) -> int:
        if v < 0:
            raise ValueError("age must be >= 0")
        return v


def search(state: DCState) -> dict:
    return {"hits": [f"doc about {state.query}"]}  # attribute access for dataclass/Pydantic


def birthday(state: PState) -> dict:
    return {"age": state.age + 1}


dc_graph = StateGraph(DCState).add_node(search).add_edge(START, "search").compile()
p_graph = StateGraph(PState).add_node(birthday).add_edge(START, "birthday").compile()

if __name__ == "__main__":
    print(dc_graph.invoke({"query": "langgraph"}))
    assert dc_graph.invoke({"query": "langgraph"})["hits"] == ["doc about langgraph"]

    assert p_graph.invoke({"age": 41})["age"] == 42
    try:
        p_graph.invoke({"age": -1})  # Pydantic validates graph INPUT
        raise AssertionError("expected validation error")
    except Exception as e:  # pydantic.ValidationError
        print("rejected:", type(e).__name__)
