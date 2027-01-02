"""Group related query parameters in one Pydantic model.

https://fastapi.tiangolo.com/tutorial/query-param-models/
"""
from typing import Annotated, Literal

from fastapi import FastAPI, Query
from fastapi.testclient import TestClient
from pydantic import BaseModel, Field

app = FastAPI()


class Filters(BaseModel):
    model_config = {"extra": "forbid"}

    limit: int = Field(100, gt=0, le=100)
    order_by: Literal["title", "year"] = "title"


@app.get("/books")
async def list_books(filters: Annotated[Filters, Query()]):
    return filters


client = TestClient(app)


def test_filters():
    assert client.get("/books?limit=5").json() == {"limit": 5, "order_by": "title"}
    assert client.get("/books?limit=0").status_code == 422


def test_unknown_parameter_is_rejected():
    assert client.get("/books?colour=red").status_code == 422
