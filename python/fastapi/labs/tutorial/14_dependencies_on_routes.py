"""Dependencies that only guard: on one route, or on the whole app.

https://fastapi.tiangolo.com/tutorial/dependencies/dependencies-in-path-operation-decorators/
https://fastapi.tiangolo.com/tutorial/dependencies/global-dependencies/
"""
from typing import Annotated

from fastapi import Depends, FastAPI, Header, HTTPException
from fastapi.testclient import TestClient


async def require_client_id(x_client_id: Annotated[str, Header()]):
    if not x_client_id.startswith("client-"):
        raise HTTPException(400, "Bad X-Client-Id")


async def require_confirmation(confirm: bool = False):
    if not confirm:
        raise HTTPException(428, "Add ?confirm=true")


app = FastAPI(dependencies=[Depends(require_client_id)])


@app.get("/reports")
async def reports():
    return ["q1"]


@app.delete("/reports", dependencies=[Depends(require_confirmation)])
async def delete_reports():
    return {"deleted": True}


def test_global_dependency():
    assert TestClient(app).get("/reports").status_code == 422
    assert TestClient(app, headers={"X-Client-Id": "nope"}).get("/reports").status_code == 400


def test_route_dependency():
    client = TestClient(app, headers={"X-Client-Id": "client-1"})
    assert client.get("/reports").status_code == 200
    assert client.delete("/reports").status_code == 428
    assert client.delete("/reports?confirm=true").json() == {"deleted": True}
