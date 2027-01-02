import uuid

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.models import Attachment
from app.repositories.pagination import paginate


async def get(
    session: AsyncSession, task_id: uuid.UUID, attachment_id: uuid.UUID
) -> Attachment | None:
    return await session.scalar(
        select(Attachment).where(Attachment.id == attachment_id, Attachment.task_id == task_id)
    )


async def list_page(
    session: AsyncSession, task_id: uuid.UUID, limit: int, skip: int
) -> tuple[list[Attachment], int]:
    query = (
        select(Attachment)
        .where(Attachment.task_id == task_id)
        .order_by(Attachment.created_at, Attachment.id)
    )
    return await paginate(session, query, limit, skip)
