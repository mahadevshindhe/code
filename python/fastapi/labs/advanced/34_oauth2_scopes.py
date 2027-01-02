"""Permissions: each route states the scopes it needs.

https://fastapi.tiangolo.com/advanced/security/oauth2-scopes/

Tokens are looked up in a dict to keep the focus on scopes. Lesson 16 shows real JWTs,
where the scopes would be a claim inside the token.
"""
from typing import Annotated

from fastapi import FastAPI, HTTPException, Security
from fastapi.security import OAuth2PasswordBearer, SecurityScopes
from fastapi.testclient import TestClient

app = FastAPI()
oauth2_scheme = OAuth2PasswordBearer(
    tokenUrl="token", scopes={"notes:read": "Read notes", "notes:write": "Change notes"}
)
TOKENS = {
    "reader": {"notes:read"},
    "editor": {"notes:read", "notes:write"},
}


async def check_scopes(needed: SecurityScopes, token: Annotated[str, Security(oauth2_scheme)]):
    if token not in TOKENS:
        raise HTTPException(401, "Invalid token", headers={"WWW-Authenticate": "Bearer"})
    if missing := set(needed.scopes) - TOKENS[token]:
        raise HTTPException(403, f"Missing scopes: {', '.join(sorted(missing))}")
    return token


@app.get("/notes")
async def read_notes(user: Annotated[str, Security(check_scopes, scopes=["notes:read"])]):
    return ["note"]


@app.post("/notes")
async def add_note(user: Annotated[str, Security(check_scopes, scopes=["notes:write"])]):
    return {"added_by": user}


client = TestClient(app)


def call(method: str, token: str):
    return client.request(method, "/notes", headers={"Authorization": f"Bearer {token}"})


def test_scopes():
    assert call("GET", "reader").status_code == 200
    assert call("POST", "reader").json() == {"detail": "Missing scopes: notes:write"}
    assert call("POST", "editor").json() == {"added_by": "editor"}
    assert call("GET", "stranger").status_code == 401
