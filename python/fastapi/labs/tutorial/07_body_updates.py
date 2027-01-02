"""PUT replaces, PATCH changes only what was sent.

https://fastapi.tiangolo.com/tutorial/body-updates/
https://fastapi.tiangolo.com/tutorial/encoder/
"""
from fastapi import FastAPI, HTTPException
from fastapi.encoders import jsonable_encoder
from fastapi.testclient import TestClient
from pydantic import BaseModel

app = FastAPI()


class Item(BaseModel):
    name: str
    price: float
    note: str | None = None


class ItemPatch(BaseModel):
    name: str | None = None
    price: float | None = None
    note: str | None = None


items = {1: {"name": "Lamp", "price": 20.0, "note": "blue"}}


@app.put("/items/{item_id}")
async def replace_item(item_id: int, item: Item) -> Item:
    items[item_id] = jsonable_encoder(item)
    return item


@app.patch("/items/{item_id}")
async def patch_item(item_id: int, patch: ItemPatch) -> Item:
    if item_id not in items:
        raise HTTPException(404, "Item not found")
    # exclude_unset tells "not sent" apart from "sent as null".
    merged = Item.model_validate(items[item_id] | patch.model_dump(exclude_unset=True))
    items[item_id] = jsonable_encoder(merged)
    return merged


client = TestClient(app, raise_server_exceptions=False)


def test_put_then_patch():
    client.put("/items/1", json={"name": "Lamp", "price": 20, "note": "blue"})
    assert client.patch("/items/1", json={"price": 15}).json() == {
        "name": "Lamp",
        "price": 15,
        "note": "blue",
    }
    assert client.patch("/items/1", json={"note": None}).json()["note"] is None
    assert client.put("/items/1", json={"name": "Desk", "price": 9}).json()["note"] is None


def test_missing_item():
    assert client.patch("/items/999", json={}).status_code == 404
