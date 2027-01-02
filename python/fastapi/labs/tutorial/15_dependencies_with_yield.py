"""Setup and cleanup around a request, including rollback on error.

https://fastapi.tiangolo.com/tutorial/dependencies/dependencies-with-yield/
"""
from typing import Annotated

from fastapi import Depends, FastAPI, HTTPException
from fastapi.testclient import TestClient

app = FastAPI()
log: list[str] = []


async def get_transaction():
    log.append("begin")
    try:
        yield "tx"
        log.append("commit")
    except Exception:
        log.append("rollback")
        raise  # swallowing it here would hide the error from FastAPI
    finally:
        log.append("close")


@app.post("/transfer")
async def transfer(amount: int, tx: Annotated[str, Depends(get_transaction)]):
    if amount <= 0:
        raise HTTPException(400, "Amount must be positive")
    return {"moved": amount}


client = TestClient(app)


def test_commit():
    log.clear()
    assert client.post("/transfer?amount=5").status_code == 200
    assert log == ["begin", "commit", "close"]


def test_rollback():
    log.clear()
    assert client.post("/transfer?amount=0").status_code == 400
    assert log == ["begin", "rollback", "close"]
