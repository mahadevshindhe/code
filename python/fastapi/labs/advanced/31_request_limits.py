"""Refuse oversized bodies and bodies without a JSON content type.

https://fastapi.tiangolo.com/advanced/request-body-limits/
https://fastapi.tiangolo.com/advanced/strict-content-type/
"""
from fastapi import FastAPI, UploadFile
from fastapi.testclient import TestClient

app = FastAPI(max_body_size=100)


@app.post("/items")
async def create_item(item: dict):
    return item


@app.post("/uploads", max_body_size=10_000)
async def upload(file: UploadFile):
    return {"size": file.size}


client = TestClient(app)


def test_app_limit():
    assert client.post("/items", json={"a": 1}).status_code == 200
    assert client.post("/items", json={"a": "x" * 200}).status_code == 413


def test_route_limit():
    assert client.post("/uploads", files={"file": b"x" * 5_000}).json() == {"size": 5_000}
    assert client.post("/uploads", files={"file": b"x" * 20_000}).status_code == 413


def test_json_needs_content_type():
    # On by default: stops other websites from posting JSON to a local API unnoticed.
    assert client.post("/items", content=b'{"a": 1}').status_code == 422
