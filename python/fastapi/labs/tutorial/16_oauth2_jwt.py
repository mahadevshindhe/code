"""Log in with a password, get a JWT, use it to identify the user.

https://fastapi.tiangolo.com/tutorial/security/first-steps/
https://fastapi.tiangolo.com/tutorial/security/oauth2-jwt/

Try it in /docs with the Authorize button: ada / wonderland
"""
import os
import secrets
from datetime import UTC, datetime, timedelta
from typing import Annotated

import jwt
from fastapi import Depends, FastAPI, HTTPException
from fastapi.security import OAuth2PasswordBearer, OAuth2PasswordRequestForm
from fastapi.testclient import TestClient
from pwdlib import PasswordHash

# Without JWT_SECRET a random key is used, so tokens stop working after a restart.
SECRET_KEY = os.environ.get("JWT_SECRET") or secrets.token_hex(32)
ALGORITHM = "HS256"

app = FastAPI()
oauth2_scheme = OAuth2PasswordBearer(tokenUrl="token")
hasher = PasswordHash.recommended()
users = {"ada": hasher.hash("wonderland")}  # demo account; only the hash is stored
DUMMY_HASH = hasher.hash("dummy")


def create_token(username: str, lifetime: timedelta = timedelta(minutes=30)) -> str:
    claims = {"sub": username, "exp": datetime.now(UTC) + lifetime}
    return jwt.encode(claims, SECRET_KEY, algorithm=ALGORITHM)


async def get_current_user(token: Annotated[str, Depends(oauth2_scheme)]) -> str:
    try:
        username = jwt.decode(token, SECRET_KEY, algorithms=[ALGORITHM])["sub"]
    except (jwt.InvalidTokenError, KeyError):
        username = None
    if username not in users:
        raise HTTPException(401, "Invalid token", headers={"WWW-Authenticate": "Bearer"})
    return username


# Plain def: password hashing is slow on purpose, so it runs in a worker thread.
@app.post("/token")
def login(form: Annotated[OAuth2PasswordRequestForm, Depends()]):
    # Verify against a dummy hash for unknown users, so timing does not reveal usernames.
    valid = hasher.verify(form.password, users.get(form.username, DUMMY_HASH))
    if not valid or form.username not in users:
        raise HTTPException(401, "Wrong username or password")
    return {"access_token": create_token(form.username), "token_type": "bearer"}


@app.get("/me")
async def me(user: Annotated[str, Depends(get_current_user)]):
    return {"username": user}


client = TestClient(app)


def get_me(token: str):
    return client.get("/me", headers={"Authorization": f"Bearer {token}"})


def test_login_and_use_token():
    response = client.post("/token", data={"username": "ada", "password": "wonderland"})
    assert get_me(response.json()["access_token"]).json() == {"username": "ada"}


def test_bad_logins():
    for username, password in [("ada", "wrong"), ("bob", "wonderland"), ("bob", "dummy")]:
        response = client.post("/token", data={"username": username, "password": password})
        assert response.status_code == 401


def test_bad_tokens():
    assert client.get("/me").status_code == 401
    assert get_me("garbage").status_code == 401
    assert get_me(create_token("ada", timedelta(seconds=-1))).status_code == 401
    forged = jwt.encode({"sub": "ada"}, "x" * 64, algorithm=ALGORITHM)
    assert get_me(forged).status_code == 401
