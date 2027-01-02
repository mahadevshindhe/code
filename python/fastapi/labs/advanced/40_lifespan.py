"""Load something once at startup, release it at shutdown.

https://fastapi.tiangolo.com/advanced/lifespan/
https://fastapi.tiangolo.com/advanced/testing-lifespan/
"""
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.testclient import TestClient

models = {}


@asynccontextmanager
async def lifespan(app: FastAPI):
    models["double"] = lambda x: x * 2  # stands in for a slow model load
    yield
    models.clear()


app = FastAPI(lifespan=lifespan)


@app.get("/predict")
async def predict(x: int):
    return models["double"](x)


def test_startup_and_shutdown():
    assert models == {}
    with TestClient(app) as client:  # lifespan only runs when used with "with"
        assert client.get("/predict?x=4").json() == 8
    assert models == {}
