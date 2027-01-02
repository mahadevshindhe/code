"""Request body: models, field rules, several bodies in one request.

https://fastapi.tiangolo.com/tutorial/body/
https://fastapi.tiangolo.com/tutorial/body-multiple-params/
https://fastapi.tiangolo.com/tutorial/body-fields/
"""
from typing import Annotated

from fastapi import Body, FastAPI
from fastapi.testclient import TestClient
from pydantic import BaseModel, Field, model_validator

app = FastAPI()


class Product(BaseModel):
    name: str = Field(min_length=1)
    price: float = Field(gt=0)
    sale_price: float | None = None

    @model_validator(mode="after")
    def sale_is_cheaper(self):
        if self.sale_price is not None and self.sale_price >= self.price:
            raise ValueError("sale_price must be below price")
        return self


class Buyer(BaseModel):
    username: str


@app.post("/products")
async def create_product(product: Product):
    return product


# Path + query + body together: FastAPI works out which is which.
@app.put("/products/{product_id}")
async def update_product(product_id: int, product: Product, notify: bool = False):
    return {"product_id": product_id, "notify": notify, **product.model_dump()}


# Two models: each is expected under its own key. Body() puts a plain value there too.
@app.post("/orders")
async def create_order(product: Product, buyer: Buyer, quantity: Annotated[int, Body(ge=1)]):
    return {"buyer": buyer.username, "total": product.price * quantity}


client = TestClient(app)
PEN = {"name": "Pen", "price": 2.5}


def test_create():
    assert client.post("/products", json=PEN).json() == {**PEN, "sale_price": None}


def test_validation():
    assert client.post("/products", json={**PEN, "price": 0}).status_code == 422
    assert client.post("/products", json={**PEN, "sale_price": 3}).status_code == 422


def test_path_query_body():
    body = client.put("/products/4?notify=true", json=PEN).json()
    assert body["product_id"] == 4 and body["notify"] is True


def test_multiple_bodies():
    order = {"product": PEN, "buyer": {"username": "ada"}, "quantity": 4}
    assert client.post("/orders", json=order).json() == {"buyer": "ada", "total": 10}
