"""Stream many JSON objects, one per line, by using yield.

https://fastapi.tiangolo.com/tutorial/stream-json-lines/
"""
from collections.abc import AsyncIterable

from fastapi import FastAPI
from fastapi.testclient import TestClient
from pydantic import BaseModel

app = FastAPI()


class Reading(BaseModel):
    sensor: str
    value: float


@app.get("/readings")
async def readings(count: int = 3) -> AsyncIterable[Reading]:
    for n in range(count):
        yield Reading(sensor="s1", value=n / 2)


def test_each_line_is_json():
    with TestClient(app).stream("GET", "/readings") as response:
        assert response.headers["content-type"].startswith("application/jsonl")
        values = [Reading.model_validate_json(line).value for line in response.iter_lines() if line]
    assert values == [0, 0.5, 1]
