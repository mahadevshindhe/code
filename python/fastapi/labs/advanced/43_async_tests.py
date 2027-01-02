"""Tests that are async themselves, for example to await other async code.

https://fastapi.tiangolo.com/advanced/async-tests/
https://fastapi.tiangolo.com/async/
"""
import asyncio

import pytest
from fastapi import FastAPI
from httpx import ASGITransport, AsyncClient

app = FastAPI()


async def fetch(n: int) -> int:
    await asyncio.sleep(0.01)
    return n


@app.get("/total")
async def total():
    # Waits for all three together, not one after another.
    return sum(await asyncio.gather(fetch(1), fetch(2), fetch(3)))


@pytest.fixture
def anyio_backend():
    return "asyncio"


@pytest.mark.anyio
async def test_total():
    async with AsyncClient(transport=ASGITransport(app=app), base_url="http://test") as client:
        response = await client.get("/total")
    assert response.json() == await fetch(6)
