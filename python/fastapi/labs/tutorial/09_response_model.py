"""Control what leaves the API: response models and status codes.

https://fastapi.tiangolo.com/tutorial/response-model/
https://fastapi.tiangolo.com/tutorial/extra-models/
https://fastapi.tiangolo.com/tutorial/response-status-code/
"""
from fastapi import FastAPI, status
from fastapi.testclient import TestClient
from pydantic import BaseModel

app = FastAPI()


class UserBase(BaseModel):
    username: str
    bio: str | None = None


class UserIn(UserBase):
    password: str


class UserOut(UserBase):
    id: int


# response_model filters the output, so the password cannot leak.
@app.post("/users", response_model=UserOut, status_code=status.HTTP_201_CREATED)
async def create_user(user: UserIn):
    return {"id": 1, **user.model_dump()}


@app.get("/users/1", response_model=UserOut, response_model_exclude_unset=True)
async def get_user():
    return {"id": 1, "username": "ada"}


@app.delete("/users/1", status_code=status.HTTP_204_NO_CONTENT)
async def delete_user() -> None:
    pass


client = TestClient(app)


def test_password_is_filtered():
    response = client.post("/users", json={"username": "ada", "password": "example-pw"})
    assert response.status_code == 201
    assert response.json() == {"id": 1, "username": "ada", "bio": None}


def test_unset_fields_are_left_out():
    assert client.get("/users/1").json() == {"id": 1, "username": "ada"}


def test_no_content():
    response = client.delete("/users/1")
    assert response.status_code == 204 and response.content == b""
