"""Read the raw request, for example to check a webhook signature.

https://fastapi.tiangolo.com/advanced/using-request-directly/
"""
import hashlib
import hmac
import os
from typing import Annotated

from fastapi import FastAPI, Header, HTTPException, Request
from fastapi.testclient import TestClient

app = FastAPI()


def sign(body: bytes, secret: str) -> str:
    return hmac.new(secret.encode(), body, hashlib.sha256).hexdigest()


@app.post("/webhook")
async def webhook(request: Request, x_signature: Annotated[str, Header()]):
    secret = os.environ.get("WEBHOOK_SECRET")
    if not secret:
        raise HTTPException(503, "WEBHOOK_SECRET is not set")
    body = await request.body()  # the exact bytes: parsed JSON would not match the signature
    if not hmac.compare_digest(sign(body, secret).encode(), x_signature.encode()):
        raise HTTPException(401, "Bad signature")
    return {"bytes": len(body)}


client = TestClient(app)


def test_signature(monkeypatch):
    monkeypatch.setenv("WEBHOOK_SECRET", "test-only")
    good = {"X-Signature": sign(b"{}", "test-only")}
    assert client.post("/webhook", content=b"{}", headers=good).json() == {"bytes": 2}
    assert client.post("/webhook", content=b"{ }", headers=good).status_code == 401


def test_secret_is_required(monkeypatch):
    monkeypatch.delenv("WEBHOOK_SECRET", raising=False)
    assert client.post("/webhook", headers={"X-Signature": "x"}).status_code == 503
