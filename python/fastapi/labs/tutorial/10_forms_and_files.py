"""HTML forms and file uploads.

https://fastapi.tiangolo.com/tutorial/request-form-models/
https://fastapi.tiangolo.com/tutorial/request-files/
https://fastapi.tiangolo.com/tutorial/request-forms-and-files/
"""
from typing import Annotated

from fastapi import FastAPI, Form, HTTPException, UploadFile
from fastapi.testclient import TestClient
from pydantic import BaseModel

app = FastAPI()


class Contact(BaseModel):
    email: str
    message: str


@app.post("/contact")
async def contact(form: Annotated[Contact, Form()]):
    return {"from": form.email, "length": len(form.message)}


@app.post("/photos")
async def upload_photos(files: list[UploadFile], album: Annotated[str, Form()]):
    # content_type is whatever the client claims; check real contents before trusting it.
    if any(f.content_type != "image/png" for f in files):
        raise HTTPException(415, "Only PNG files are accepted")
    return {"album": album, "sizes": {f.filename: len(await f.read()) for f in files}}


client = TestClient(app)


def test_form():
    response = client.post("/contact", data={"email": "a@example.com", "message": "hello"})
    assert response.json() == {"from": "a@example.com", "length": 5}


def test_files_with_form_field():
    files = [("files", ("a.png", b"123", "image/png")), ("files", ("b.png", b"1", "image/png"))]
    response = client.post("/photos", files=files, data={"album": "trip"})
    assert response.json() == {"album": "trip", "sizes": {"a.png": 3, "b.png": 1}}


def test_wrong_type():
    files = {"files": ("a.txt", b"x", "text/plain")}
    assert client.post("/photos", files=files, data={"album": "trip"}).status_code == 415
