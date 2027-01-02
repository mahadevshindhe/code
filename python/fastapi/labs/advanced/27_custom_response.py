"""Return HTML, plain text, redirects and downloads.

https://fastapi.tiangolo.com/advanced/custom-response/
"""
from fastapi import FastAPI
from fastapi.responses import FileResponse, HTMLResponse, PlainTextResponse, RedirectResponse
from fastapi.testclient import TestClient

app = FastAPI()


@app.get("/page", response_class=HTMLResponse)
async def page():
    return "<h1>Hello</h1>"


@app.get("/robots.txt", response_class=PlainTextResponse)
async def robots():
    return "User-agent: *"


@app.get("/old")
async def old():
    return RedirectResponse("/page", status_code=301)


@app.get("/source")
async def source():
    return FileResponse(__file__, filename="lesson.py")


client = TestClient(app)


def test_content_types():
    assert client.get("/page").headers["content-type"].startswith("text/html")
    assert client.get("/robots.txt").text == "User-agent: *"


def test_redirect():
    response = client.get("/old", follow_redirects=False)
    assert response.status_code == 301 and response.headers["location"] == "/page"


def test_download():
    assert 'filename="lesson.py"' in client.get("/source").headers["content-disposition"]
