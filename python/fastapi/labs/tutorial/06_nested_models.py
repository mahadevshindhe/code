"""Nested models, richer data types, and examples shown in /docs.

https://fastapi.tiangolo.com/tutorial/body-nested-models/
https://fastapi.tiangolo.com/tutorial/extra-data-types/
https://fastapi.tiangolo.com/tutorial/schema-extra-example/
"""
from datetime import datetime, timedelta
from uuid import UUID

from fastapi import FastAPI
from fastapi.testclient import TestClient
from pydantic import BaseModel, HttpUrl

app = FastAPI()


class Speaker(BaseModel):
    name: str
    website: HttpUrl | None = None


class Talk(BaseModel):
    model_config = {
        "json_schema_extra": {
            "examples": [
                {
                    "id": "0b7c4b5e-3c0f-4c39-9b36-0f3f8b1f9a11",
                    "starts_at": "2027-01-15T10:00:00Z",
                    "length": "PT45M",
                    "speakers": [{"name": "Ada", "website": "https://example.com"}],
                    "tags": ["python"],
                }
            ]
        }
    }

    id: UUID
    starts_at: datetime
    length: timedelta
    speakers: list[Speaker]
    tags: set[str] = set()


@app.post("/talks")
async def create_talk(talk: Talk):
    return {
        "ends_at": talk.starts_at + talk.length,
        "speakers": [s.name for s in talk.speakers],
        "tags": sorted(talk.tags),
    }


client = TestClient(app)
EXAMPLE = Talk.model_config["json_schema_extra"]["examples"][0]


def test_parses_types_and_removes_duplicates():
    body = client.post("/talks", json={**EXAMPLE, "tags": ["b", "a", "a"]}).json()
    assert body == {"ends_at": "2027-01-15T10:45:00+00:00", "speakers": ["Ada"], "tags": ["a", "b"]}


def test_error_points_at_nested_field():
    bad = {**EXAMPLE, "speakers": [{"name": "Ada", "website": "nope"}]}
    error = client.post("/talks", json=bad).json()["detail"][0]
    assert error["loc"] == ["body", "speakers", 0, "website"]
