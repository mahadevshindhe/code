"""The browser's built-in login prompt.

https://fastapi.tiangolo.com/advanced/security/http-basic-auth/

Set ADMIN_PASSWORD before running. Basic auth needs HTTPS outside your own machine.
"""
import os
import secrets
from typing import Annotated

from fastapi import Depends, FastAPI, HTTPException
from fastapi.security import HTTPBasic, HTTPBasicCredentials
from fastapi.testclient import TestClient

app = FastAPI()
security = HTTPBasic()


def get_admin(credentials: Annotated[HTTPBasicCredentials, Depends(security)]) -> str:
    password = os.environ.get("ADMIN_PASSWORD", "")
    # compare_digest takes the same time wherever the first difference is.
    user_ok = secrets.compare_digest(credentials.username.encode(), b"admin")
    password_ok = secrets.compare_digest(credentials.password.encode(), password.encode())
    if not (password and user_ok and password_ok):
        raise HTTPException(401, "Wrong login", headers={"WWW-Authenticate": "Basic"})
    return credentials.username


@app.get("/admin")
def admin(user: Annotated[str, Depends(get_admin)]):
    return {"hello": user}


client = TestClient(app)


def test_login(monkeypatch):
    monkeypatch.setenv("ADMIN_PASSWORD", "test-only")
    assert client.get("/admin", auth=("admin", "test-only")).json() == {"hello": "admin"}
    assert client.get("/admin", auth=("admin", "nope")).status_code == 401
    assert client.get("/admin").headers["www-authenticate"].startswith("Basic")


def test_no_password_configured_means_no_access(monkeypatch):
    monkeypatch.delenv("ADMIN_PASSWORD", raising=False)
    assert client.get("/admin", auth=("admin", "")).status_code == 401
