"""Document requests that YOUR app sends to others. You still write the sending code.

https://fastapi.tiangolo.com/advanced/openapi-webhooks/
https://fastapi.tiangolo.com/advanced/openapi-callbacks/

Webhook: sent to every subscriber. Callback: sent to a URL given in one request.
"""
from fastapi import APIRouter, FastAPI
from fastapi.testclient import TestClient
from pydantic import BaseModel, HttpUrl

app = FastAPI()
callbacks = APIRouter()


class Payment(BaseModel):
    invoice_id: int
    paid: bool


@app.webhooks.post("payment-received")
async def payment_received(body: Payment):
    """We send this to every subscriber when a payment arrives."""


@callbacks.post("{$callback_url}/invoices/{$request.body.invoice_id}")
async def invoice_paid(body: Payment):
    """We send this to the callback_url of that invoice."""


@app.post("/invoices", callbacks=callbacks.routes)
async def create_invoice(callback_url: HttpUrl):
    return {"created": True}


def test_both_are_documented():
    schema = TestClient(app).get("/openapi.json").json()
    assert "payment-received" in schema["webhooks"]
    assert "invoice_paid" in schema["paths"]["/invoices"]["post"]["callbacks"]
