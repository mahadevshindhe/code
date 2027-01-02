"""Offer a function to AI assistants as an MCP tool, and to everyone else as an API.

https://fastapi.tiangolo.com/tutorial/mcp/

The tool is open to anyone who can reach /mcp: FastAPI dependencies do not protect it.
"""
import asyncio

from fastapi import FastAPI
from fastapi.testclient import TestClient
from fastmcp import Client

app = FastAPI()
mcp = app.mcp()
stock = {"pen": 5}


@mcp.tool
@app.get("/stock/{item}")
def get_stock(item: str) -> int:
    """Number of units in stock."""
    return stock.get(item, 0)


def test_as_api():
    assert TestClient(app).get("/stock/pen").json() == 5


def test_as_mcp_tool():
    async def call():
        async with Client(mcp) as client:
            return await client.call_tool("get_stock", {"item": "pen"})

    assert asyncio.run(call()).data == 5
