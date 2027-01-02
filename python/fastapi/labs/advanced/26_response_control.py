"""Set status, headers and cookies, or return a Response yourself.

https://fastapi.tiangolo.com/advanced/response-directly/
https://fastapi.tiangolo.com/advanced/response-change-status-code/
https://fastapi.tiangolo.com/advanced/response-headers/
https://fastapi.tiangolo.com/advanced/response-cookies/
"""
from fastapi import FastAPI, Response
from fastapi.responses import JSONResponse
from fastapi.testclient import TestClient

app = FastAPI()
notes = {"a": "first"}


# Ask for a Response parameter to change details and still return normal data.
@app.put("/notes/{key}")
async def put_note(key: str, text: str, response: Response):
    if key not in notes:
        response.status_code = 201
        response.headers["Location"] = f"/notes/{key}"
    notes[key] = text
    return {"key": key, "text": text}


@app.post("/session")
async def start_session(response: Response):
    response.set_cookie("theme", "dark", httponly=True, secure=True, samesite="lax")
    return {"ok": True}


# Returning a Response skips validation and conversion by FastAPI.
@app.get("/teapot")
async def teapot():
    return JSONResponse({"error": "I am a teapot"}, status_code=418)


client = TestClient(app)


def test_status_depends_on_result():
    notes.clear()
    created = client.put("/notes/b?text=x")
    assert created.status_code == 201 and created.headers["Location"] == "/notes/b"
    assert client.put("/notes/b?text=y").status_code == 200


def test_cookie():
    cookie = client.post("/session").headers["set-cookie"]
    assert cookie.startswith("theme=dark") and "HttpOnly" in cookie and "Secure" in cookie


def test_direct_response():
    assert client.get("/teapot").status_code == 418
