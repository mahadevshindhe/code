"""Path parameters: types, enums, numeric limits, paths inside paths.

https://fastapi.tiangolo.com/tutorial/path-params/
https://fastapi.tiangolo.com/tutorial/path-params-numeric-validations/
"""
from enum import StrEnum
from typing import Annotated

from fastapi import FastAPI, Path
from fastapi.testclient import TestClient

app = FastAPI()


class Genre(StrEnum):
    fiction = "fiction"
    science = "science"


# Order matters: declared after /books/{book_id}, "latest" would be parsed as an id.
@app.get("/books/latest")
async def latest_book():
    return {"book_id": 99}


@app.get("/books/{book_id}")
async def get_book(book_id: Annotated[int, Path(ge=1, le=1000)]):
    return {"book_id": book_id}


@app.get("/genres/{genre}")
async def get_genre(genre: Genre):
    return {"genre": genre, "is_science": genre is Genre.science}


@app.get("/files/{file_path:path}")
async def get_file(file_path: str):
    return {"file_path": file_path}


client = TestClient(app)


def test_converts_and_validates():
    assert client.get("/books/7").json() == {"book_id": 7}
    assert client.get("/books/0").status_code == 422
    assert client.get("/books/abc").status_code == 422


def test_fixed_path_wins():
    assert client.get("/books/latest").json() == {"book_id": 99}


def test_enum():
    assert client.get("/genres/science").json()["is_science"] is True
    assert client.get("/genres/poetry").status_code == 422


def test_path_with_slashes():
    assert client.get("/files/a/b.txt").json() == {"file_path": "a/b.txt"}
