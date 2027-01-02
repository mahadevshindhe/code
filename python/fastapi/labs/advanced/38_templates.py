"""Render HTML pages with Jinja2.

https://fastapi.tiangolo.com/advanced/templates/
"""
from pathlib import Path
from typing import Annotated

from fastapi import FastAPI, Query, Request
from fastapi.responses import HTMLResponse
from fastapi.templating import Jinja2Templates
from fastapi.testclient import TestClient

app = FastAPI()
templates = Jinja2Templates(directory=Path(__file__).parent / "templates")


@app.get("/items/{name}", response_class=HTMLResponse)
async def show_item(request: Request, name: str, tag: Annotated[list[str], Query()] = []):
    return templates.TemplateResponse(
        request=request, name="item.html", context={"name": name, "tags": tag}
    )


client = TestClient(app)


def test_page():
    html = client.get("/items/desk?tag=wood").text
    assert "<h1>desk</h1>" in html and "<li>wood</li>" in html
    assert "/items/lamp" in html


def test_user_input_is_escaped():
    assert "<b>" not in client.get("/items/<b>x").text
