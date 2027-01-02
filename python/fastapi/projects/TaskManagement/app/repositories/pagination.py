from typing import Any

from sqlalchemy import Select, func, select
from sqlalchemy.ext.asyncio import AsyncSession


async def paginate(
    session: AsyncSession, query: Select[Any], limit: int, skip: int
) -> tuple[list[Any], int]:
    count = select(func.count()).select_from(query.order_by(None).subquery())
    total = await session.scalar(count) or 0
    rows = await session.scalars(query.limit(limit).offset(skip))
    return list(rows), total
