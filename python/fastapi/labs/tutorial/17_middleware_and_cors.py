"""Run code around every request, and allow a browser app from another origin.

https://fastapi.tiangolo.com/tutorial/middleware/
https://fastapi.tiangolo.com/tutorial/cors/
"""
import logging
import time

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.testclient import TestClient

app = FastAPI()
logger = logging.getLogger("uvicorn.error")


@app.middleware("http")
async def time_requests(request: Request, call_next):
    start = time.perf_counter()
    response = await call_next(request)
    elapsed = time.perf_counter() - start
    response.headers["X-Process-Time"] = f"{elapsed:.4f}"
    logger.info("%s %s took %.4fs", request.method, request.url.path, elapsed)
    return response


# Added last, so it is the outermost layer and runs first.
app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:5173"],
    allow_methods=["GET", "POST"],
    allow_credentials=True,
)


@app.get("/")
async def root():
    return "ok"


client = TestClient(app)


def test_timing_header():
    assert float(client.get("/").headers["X-Process-Time"]) >= 0


def test_cors():
    allowed = client.get("/", headers={"Origin": "http://localhost:5173"})
    assert allowed.headers["access-control-allow-origin"] == "http://localhost:5173"
    other = client.get("/", headers={"Origin": "https://other.example.com"})
    assert "access-control-allow-origin" not in other.headers


def test_preflight_rejects_method():
    headers = {"Origin": "http://localhost:5173", "Access-Control-Request-Method": "DELETE"}
    assert client.options("/", headers=headers).status_code == 400
