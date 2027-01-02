"""Make /docs useful: titles, tags, summaries, deprecation.

https://fastapi.tiangolo.com/tutorial/path-operation-configuration/
https://fastapi.tiangolo.com/tutorial/metadata/
"""
from fastapi import FastAPI
from fastapi.testclient import TestClient

app = FastAPI(
    title="Library API",
    version="1.2.0",
    description="Shows how metadata appears in `/docs`.",
    openapi_tags=[{"name": "books", "description": "Everything about books"}],
)


@app.get("/books", tags=["books"], summary="List books", response_description="Book titles")
async def list_books() -> list[str]:
    """Return **all** titles. This docstring is shown as Markdown in the docs."""
    return ["Dune"]


@app.get("/old-books", tags=["books"], deprecated=True)
async def old_books() -> list[str]:
    return ["Dune"]


@app.get("/health", include_in_schema=False)
async def health():
    return "ok"


client = TestClient(app)


def test_schema():
    schema = client.get("/openapi.json").json()
    assert schema["info"]["title"] == "Library API"
    assert schema["paths"]["/books"]["get"]["summary"] == "List books"
    assert schema["paths"]["/old-books"]["get"]["deprecated"] is True


def test_hidden_route_still_works():
    assert "/health" not in client.get("/openapi.json").json()["paths"]
    assert client.get("/health").status_code == 200
