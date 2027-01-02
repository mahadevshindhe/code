"""Dependencies that take settings: an object with __call__.

https://fastapi.tiangolo.com/advanced/advanced-dependencies/
"""
import time
from typing import Annotated

from fastapi import Depends, FastAPI, HTTPException
from fastapi.testclient import TestClient

app = FastAPI()


class RateLimit:
    # shortcut: one shared in-memory counter, use Redis for per-user limits or several workers
    def __init__(self, times: int, seconds: float):
        self.times, self.seconds = times, seconds
        self.calls: list[float] = []

    async def __call__(self) -> int:
        now = time.monotonic()
        self.calls = [t for t in self.calls if now - t < self.seconds]
        if len(self.calls) >= self.times:
            raise HTTPException(429, "Too many requests")
        self.calls.append(now)
        return self.times - len(self.calls)


@app.get("/cheap")
async def cheap(left: Annotated[int, Depends(RateLimit(times=100, seconds=60))]):
    return {"left": left}


@app.get("/expensive")
async def expensive(left: Annotated[int, Depends(RateLimit(times=2, seconds=60))]):
    return {"left": left}


def test_each_route_has_its_own_limit():
    client = TestClient(app)
    assert [client.get("/expensive").status_code for _ in range(3)] == [200, 200, 429]
    assert client.get("/cheap").json() == {"left": 99}
