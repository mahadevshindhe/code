"""Read headers and cookies, one by one or as a model.

https://fastapi.tiangolo.com/tutorial/header-params/
https://fastapi.tiangolo.com/tutorial/cookie-params/
https://fastapi.tiangolo.com/tutorial/header-param-models/
"""
from typing import Annotated

from fastapi import Cookie, FastAPI, Header
from fastapi.testclient import TestClient
from pydantic import BaseModel

app = FastAPI()


class TraceHeaders(BaseModel):
    x_request_id: str
    x_tag: list[str] = []


# user_agent is read from the User-Agent header: underscores become hyphens.
@app.get("/whoami")
async def whoami(
    user_agent: Annotated[str | None, Header()] = None,
    session_id: Annotated[str | None, Cookie()] = None,
):
    return {"user_agent": user_agent, "session_id": session_id}


@app.get("/trace")
async def trace(headers: Annotated[TraceHeaders, Header()]):
    return headers


def test_header_and_cookie():
    client = TestClient(app, cookies={"session_id": "abc"})
    response = client.get("/whoami", headers={"User-Agent": "lesson"})
    assert response.json() == {"user_agent": "lesson", "session_id": "abc"}


def test_header_model():
    client = TestClient(app)
    headers = [("X-Request-Id", "r1"), ("X-Tag", "a"), ("X-Tag", "b")]
    assert client.get("/trace", headers=headers).json() == {"x_request_id": "r1", "x_tag": ["a", "b"]}
    assert client.get("/trace").status_code == 422
