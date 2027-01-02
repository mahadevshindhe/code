"""Split an app into routers.

https://fastapi.tiangolo.com/tutorial/bigger-applications/

In a real project each router lives in its own file (routers/users.py,
routers/admin.py) and main.py only imports and includes them.
"""
from typing import Annotated

from fastapi import APIRouter, Depends, FastAPI, Header, HTTPException
from fastapi.testclient import TestClient

# --- routers/users.py
users = APIRouter(prefix="/users", tags=["users"])


@users.get("/")
async def list_users():
    return ["ada", "alan"]


# --- routers/admin.py
async def require_admin(x_role: Annotated[str | None, Header()] = None):
    # Shows router-wide dependencies only: a header is not real security, see lesson 16.
    if x_role != "admin":
        raise HTTPException(403, "Admins only")


admin = APIRouter(tags=["admin"], dependencies=[Depends(require_admin)])


@admin.get("/stats")
async def stats():
    return {"users": 2}


# --- main.py
app = FastAPI()
app.include_router(users)
app.include_router(admin, prefix="/admin")

client = TestClient(app)


def test_routers():
    assert client.get("/users/").json() == ["ada", "alan"]
    assert client.get("/admin/stats").status_code == 403
    assert client.get("/admin/stats", headers={"X-Role": "admin"}).json() == {"users": 2}
