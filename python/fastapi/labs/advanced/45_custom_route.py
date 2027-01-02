"""Change how a group of routes handles requests, with a custom APIRoute.

https://fastapi.tiangolo.com/how-to/custom-request-and-route/
"""
from collections.abc import Callable

from fastapi import APIRouter, FastAPI, Request, Response
from fastapi.routing import APIRoute
from fastapi.testclient import TestClient

app = FastAPI()


class NoCacheRoute(APIRoute):
    def get_route_handler(self) -> Callable:
        original = super().get_route_handler()

        async def handler(request: Request) -> Response:
            response = await original(request)
            response.headers["Cache-Control"] = "no-store"
            return response

        return handler


private = APIRouter(route_class=NoCacheRoute)


@private.get("/account")
async def account():
    return {"balance": 10}


app.include_router(private)


@app.get("/public")
async def public():
    return "ok"


def test_only_private_routes_change():
    client = TestClient(app)
    assert client.get("/account").headers["cache-control"] == "no-store"
    assert "cache-control" not in client.get("/public").headers
