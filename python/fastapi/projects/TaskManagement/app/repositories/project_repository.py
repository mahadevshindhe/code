import uuid

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.models import Project
from app.repositories.pagination import paginate


async def get(session: AsyncSession, project_id: uuid.UUID) -> Project | None:
    return await session.scalar(
        select(Project).where(Project.id == project_id, Project.deleted_at.is_(None))
    )


async def list_page(
    session: AsyncSession, owner_id: uuid.UUID | None, limit: int, skip: int
) -> tuple[list[Project], int]:
    """Projects of one owner, or of everyone when owner_id is None."""
    query = select(Project).where(Project.deleted_at.is_(None))
    if owner_id is not None:
        query = query.where(Project.owner_id == owner_id)
    query = query.order_by(Project.created_at.desc(), Project.id)
    return await paginate(session, query, limit, skip)
