import uuid

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.models import User
from app.repositories.pagination import paginate


async def get(session: AsyncSession, user_id: uuid.UUID) -> User | None:
    return await session.get(User, user_id)


async def get_by_email(session: AsyncSession, email: str) -> User | None:
    return await session.scalar(select(User).where(User.email == email))


async def list_page(session: AsyncSession, limit: int, skip: int) -> tuple[list[User], int]:
    return await paginate(session, select(User).order_by(User.created_at, User.id), limit, skip)
