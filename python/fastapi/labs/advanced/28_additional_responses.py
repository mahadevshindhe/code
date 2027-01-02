"""Document the error responses a route can give.

https://fastapi.tiangolo.com/advanced/additional-responses/
"""
from fastapi import FastAPI
from fastapi.responses import JSONResponse
from fastapi.testclient import TestClient
from pydantic import BaseModel

app = FastAPI()


class Item(BaseModel):
    id: int


class Problem(BaseModel):
    message: str


@app.get("/items/{item_id}", responses={404: {"model": Problem, "description": "No such item"}})
async def get_item(item_id: int) -> Item:
    if item_id != 1:
        return JSONResponse(Problem(message="No such item").model_dump(), status_code=404)
    return Item(id=item_id)


client = TestClient(app)


def test_responses():
    assert client.get("/items/1").json() == {"id": 1}
    assert client.get("/items/2").json() == {"message": "No such item"}


def test_documented():
    responses = client.get("/openapi.json").json()["paths"]["/items/{item_id}"]["get"]["responses"]
    assert responses["404"]["description"] == "No such item"
