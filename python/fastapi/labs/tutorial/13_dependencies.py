"""Dependencies: share logic with functions, classes and sub-dependencies.

https://fastapi.tiangolo.com/tutorial/dependencies/
https://fastapi.tiangolo.com/tutorial/dependencies/classes-as-dependencies/
https://fastapi.tiangolo.com/tutorial/dependencies/sub-dependencies/
"""
from typing import Annotated

from fastapi import Depends, FastAPI, Header
from fastapi.testclient import TestClient

app = FastAPI()


class Pagination:
    def __init__(self, page: int = 1, size: int = 10):
        self.offset = (page - 1) * size
        self.size = size


def get_language(accept_language: Annotated[str, Header()] = "en") -> str:
    return accept_language.split(",")[0]


# Depends on another dependency.
def get_greeting(language: Annotated[str, Depends(get_language)]) -> str:
    return {"es": "Hola", "fr": "Bonjour"}.get(language, "Hello")


# Give a dependency a name once, then reuse it as a type.
PageDep = Annotated[Pagination, Depends()]
GreetingDep = Annotated[str, Depends(get_greeting)]


@app.get("/numbers")
async def numbers(page: PageDep):
    return list(range(page.offset, page.offset + page.size))


@app.get("/greet/{name}")
async def greet(name: str, greeting: GreetingDep):
    return f"{greeting} {name}"


client = TestClient(app)


def test_class_dependency():
    assert client.get("/numbers?page=2&size=3").json() == [3, 4, 5]


def test_sub_dependency():
    assert client.get("/greet/Ada", headers={"Accept-Language": "es,en"}).json() == "Hola Ada"
    assert client.get("/greet/Ada", headers={"Accept-Language": "xx"}).json() == "Hello Ada"
