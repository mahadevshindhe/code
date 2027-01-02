"""Query parameters: defaults, optional, required, lists, custom checks.

https://fastapi.tiangolo.com/tutorial/query-params/
https://fastapi.tiangolo.com/tutorial/query-params-str-validations/
"""
from typing import Annotated

from fastapi import FastAPI, Query
from fastapi.testclient import TestClient
from pydantic import AfterValidator

app = FastAPI()
BOOKS = ["dune", "emma", "ulysses"]


def check_isbn(value: str) -> str:
    if not value.startswith("isbn-"):
        raise ValueError("must start with 'isbn-'")
    return value


@app.get("/books")
async def list_books(skip: int = 0, limit: int = 2, newest: bool = False):
    books = BOOKS[::-1] if newest else BOOKS
    return books[skip : skip + limit]


@app.get("/search")
async def search(
    q: Annotated[str, Query(min_length=3, max_length=20)],
    tag: Annotated[list[str], Query()] = [],
    author: str | None = None,
):
    return {"q": q, "tag": tag, "author": author}


@app.get("/lookup")
async def lookup(isbn: Annotated[str, AfterValidator(check_isbn)]):
    return {"isbn": isbn}


client = TestClient(app)


def test_defaults_and_bool():
    assert client.get("/books").json() == ["dune", "emma"]
    assert client.get("/books?limit=1&newest=yes").json() == ["ulysses"]


def test_required_and_list():
    assert client.get("/search").status_code == 422
    assert client.get("/search?q=ab").status_code == 422
    body = client.get("/search?q=space&tag=a&tag=b").json()
    assert body == {"q": "space", "tag": ["a", "b"], "author": None}


def test_custom_validator():
    assert client.get("/lookup?isbn=isbn-1").status_code == 200
    assert client.get("/lookup?isbn=1").status_code == 422
