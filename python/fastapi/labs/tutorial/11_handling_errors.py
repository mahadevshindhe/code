"""HTTPException, your own exceptions, and changing the 422 body.

https://fastapi.tiangolo.com/tutorial/handling-errors/
"""
from fastapi import FastAPI, HTTPException, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from fastapi.testclient import TestClient

app = FastAPI()
stock = {1: 3}


class OutOfStock(Exception):
    def __init__(self, left: int):
        self.left = left


@app.exception_handler(OutOfStock)
async def out_of_stock(request: Request, exc: OutOfStock):
    return JSONResponse({"error": "out_of_stock", "left": exc.left}, status_code=409)


@app.exception_handler(RequestValidationError)
async def invalid_request(request: Request, exc: RequestValidationError):
    fields = {".".join(map(str, e["loc"])): e["msg"] for e in exc.errors()}
    return JSONResponse({"error": "invalid", "fields": fields}, status_code=422)


@app.post("/items/{item_id}/buy")
async def buy(item_id: int, quantity: int = 1):
    if item_id not in stock:
        raise HTTPException(404, detail="Item not found", headers={"X-Error": "unknown-item"})
    if quantity > stock[item_id]:
        raise OutOfStock(left=stock[item_id])
    return {"bought": quantity}


client = TestClient(app)


def test_http_exception():
    response = client.post("/items/9/buy")
    assert response.status_code == 404
    assert response.json() == {"detail": "Item not found"}
    assert response.headers["X-Error"] == "unknown-item"


def test_custom_exception():
    response = client.post("/items/1/buy?quantity=5")
    assert response.status_code == 409
    assert response.json() == {"error": "out_of_stock", "left": 3}


def test_custom_422():
    response = client.post("/items/abc/buy")
    assert response.status_code == 422
    assert "path.item_id" in response.json()["fields"]
