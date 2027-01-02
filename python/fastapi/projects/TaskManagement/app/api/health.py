from fastapi import APIRouter
from sqlalchemy import text

from app.core.dependencies import SessionDep

router = APIRouter(tags=["system"])


@router.get("/health")
async def health(session: SessionDep) -> dict[str, str]:
    """200 when the API is up and can reach its database, 500 otherwise."""
    await session.execute(text("SELECT 1"))
    return {"status": "ok"}
