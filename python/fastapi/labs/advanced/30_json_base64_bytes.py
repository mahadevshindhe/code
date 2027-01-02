"""Carry small binary values inside JSON. For real files, prefer uploads (lesson 10).

https://fastapi.tiangolo.com/advanced/json-base64-bytes/
"""
import base64

from fastapi import FastAPI
from fastapi.testclient import TestClient
from pydantic import BaseModel

app = FastAPI()


class Blob(BaseModel):
    model_config = {"val_json_bytes": "base64", "ser_json_bytes": "base64"}

    data: bytes


@app.post("/reverse")
async def reverse(blob: Blob) -> Blob:
    return Blob(data=blob.data[::-1])


def test_round_trip():
    payload = {"data": base64.b64encode(b"\x00\x01\x02").decode()}
    body = TestClient(app).post("/reverse", json=payload).json()
    assert base64.b64decode(body["data"]) == b"\x02\x01\x00"
