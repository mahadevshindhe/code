"""Push events to a browser (EventSource), resuming after a disconnect.

https://fastapi.tiangolo.com/tutorial/server-sent-events/
"""
from collections.abc import AsyncIterable
from typing import Annotated

from fastapi import FastAPI, Header
from fastapi.sse import EventSourceResponse, ServerSentEvent
from fastapi.testclient import TestClient

app = FastAPI()
STEPS = ["download", "convert", "publish"]


@app.get("/progress", response_class=EventSourceResponse)
async def progress(
    last_event_id: Annotated[int, Header()] = 0,
) -> AsyncIterable[ServerSentEvent]:
    # A reconnecting browser sends the last id it saw, so it gets only what it missed.
    for number, step in enumerate(STEPS, start=1):
        if number > last_event_id:
            yield ServerSentEvent(data={"step": step}, event="progress", id=str(number))


client = TestClient(app)


def test_events():
    response = client.get("/progress")
    assert response.headers["content-type"].startswith("text/event-stream")
    assert response.text.count("event: progress") == 3
    assert "id: 1" in response.text


def test_resume():
    text = client.get("/progress", headers={"Last-Event-ID": "2"}).text
    assert "publish" in text and "convert" not in text
