"""Mount one app inside another, and run behind a path prefix.

https://fastapi.tiangolo.com/advanced/sub-applications/
https://fastapi.tiangolo.com/advanced/behind-a-proxy/

The mounted app has its own docs at /v1/docs.
"""
from fastapi import FastAPI, Request
from fastapi.testclient import TestClient

app = FastAPI()
v1 = FastAPI(title="Version 1")


@app.get("/")
async def root(request: Request):
    return {"root_path": request.scope.get("root_path", "")}


@v1.get("/hello")
async def hello():
    return "hello from v1"


app.mount("/v1", v1)


def test_mounted_app():
    client = TestClient(app)
    assert client.get("/v1/hello").json() == "hello from v1"
    assert "/v1/hello" not in client.get("/openapi.json").json()["paths"]
    assert "/hello" in client.get("/v1/openapi.json").json()["paths"]


def test_behind_proxy():
    # Same as: fastapi run --root-path /api
    client = TestClient(app, root_path="/api")
    assert client.get("/").json() == {"root_path": "/api"}
    assert client.get("/openapi.json").json()["servers"] == [{"url": "/api"}]
