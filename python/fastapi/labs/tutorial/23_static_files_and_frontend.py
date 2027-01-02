"""Serve plain files, or a built frontend with client-side routing.

https://fastapi.tiangolo.com/tutorial/static-files/
https://fastapi.tiangolo.com/tutorial/frontend/
"""
from pathlib import Path

from fastapi import FastAPI
from fastapi.staticfiles import StaticFiles
from fastapi.testclient import TestClient

SITE = Path(__file__).parent / "site"

app = FastAPI()


@app.get("/api/hello")
async def hello():
    return {"message": "Hello from the API"}


app.mount("/static", StaticFiles(directory=SITE), name="static")
app.frontend("/", directory=SITE)  # routes and mounts above are checked first

client = TestClient(app)
BROWSER = {"Accept": "text/html"}


def test_api_static_and_frontend():
    assert client.get("/api/hello").json()["message"] == "Hello from the API"
    assert client.get("/static/app.js").status_code == 200
    assert "<h1>" in client.get("/", headers=BROWSER).text


def test_client_side_route_gets_index():
    assert "<h1>" in client.get("/settings/profile", headers=BROWSER).text
    assert client.get("/missing.js").status_code == 404
