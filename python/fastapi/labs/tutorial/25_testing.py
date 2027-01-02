"""Test without the real thing: replace a dependency, check many inputs at once.

https://fastapi.tiangolo.com/tutorial/testing/
https://fastapi.tiangolo.com/advanced/testing-dependencies/
"""
from typing import Annotated

import pytest
from fastapi import Depends, FastAPI
from fastapi.testclient import TestClient

app = FastAPI()


def get_exchange_rate() -> float:
    raise RuntimeError("This would call a paid external service")


@app.get("/convert")
def convert(amount: float, rate: Annotated[float, Depends(get_exchange_rate)]):
    return {"result": round(amount * rate, 2)}


@pytest.fixture
def client():
    app.dependency_overrides[get_exchange_rate] = lambda: 1.5
    yield TestClient(app)
    app.dependency_overrides.clear()


@pytest.mark.parametrize(("amount", "expected"), [(10, 15), (0, 0), (2.222, 3.33)])
def test_convert(client, amount, expected):
    assert client.get("/convert", params={"amount": amount}).json() == {"result": expected}


def test_real_dependency_is_restored():
    with pytest.raises(RuntimeError):
        TestClient(app).get("/convert?amount=1")
