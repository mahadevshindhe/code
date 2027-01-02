"""Standard dataclasses work where Pydantic models do.

https://fastapi.tiangolo.com/advanced/dataclasses/
"""
from dataclasses import dataclass, field

from fastapi import FastAPI
from fastapi.testclient import TestClient

app = FastAPI()


@dataclass
class Recipe:
    name: str
    minutes: int
    steps: list[str] = field(default_factory=list)


@app.post("/recipes")
async def create_recipe(recipe: Recipe) -> Recipe:
    return recipe


client = TestClient(app)


def test_dataclass_is_validated():
    body = client.post("/recipes", json={"name": "Tea", "minutes": "4"}).json()
    assert body == {"name": "Tea", "minutes": 4, "steps": []}
    assert client.post("/recipes", json={"name": "Tea"}).status_code == 422
