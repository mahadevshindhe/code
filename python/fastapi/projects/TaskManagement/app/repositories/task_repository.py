import uuid

from sqlalchemy import Select, select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import contains_eager

from app.models import Project, Task
from app.repositories.pagination import paginate
from app.schemas.task import SortOrder, TaskQuery


def _live_tasks() -> Select[Task]:
    """Tasks that are not deleted, in projects that are not deleted."""
    return (
        select(Task)
        .join(Task.project)
        .where(Task.deleted_at.is_(None), Project.deleted_at.is_(None))
    )


async def get(session: AsyncSession, task_id: uuid.UUID) -> Task | None:
    query = _live_tasks().where(Task.id == task_id).options(contains_eager(Task.project))
    return await session.scalar(query)


async def list_page(
    session: AsyncSession, params: TaskQuery, project_id: uuid.UUID | None = None
) -> tuple[list[Task], int]:
    query = _live_tasks()
    if project_id is not None:
        query = query.where(Task.project_id == project_id)
    if params.status is not None:
        query = query.where(Task.status == params.status)
    if params.priority is not None:
        query = query.where(Task.priority == params.priority)
    if params.assignee_id is not None:
        query = query.where(Task.assignee_id == params.assignee_id)
    if params.due_after is not None:
        query = query.where(Task.due_date >= params.due_after)
    if params.due_before is not None:
        query = query.where(Task.due_date <= params.due_before)
    if params.search:
        query = query.where(Task.title.icontains(params.search, autoescape=True))

    column = getattr(Task, params.sort_by)
    direction = column.desc() if params.order == SortOrder.DESC else column.asc()
    query = query.order_by(direction.nulls_last(), Task.id)
    return await paginate(session, query, params.limit, params.skip)
