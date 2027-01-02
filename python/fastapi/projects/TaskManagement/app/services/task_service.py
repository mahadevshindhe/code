import uuid

from fastapi import BackgroundTasks
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.exceptions import BadRequestError, ForbiddenError, NotFoundError
from app.db.base import utcnow
from app.models import Task, TaskStatus, User
from app.repositories import task_repository, user_repository
from app.schemas.task import TaskCreate, TaskQuery, TaskUpdate
from app.services import notification_service, project_service


async def _get_assignee(session: AsyncSession, user_id: uuid.UUID) -> User:
    assignee = await user_repository.get(session, user_id)
    if assignee is None or not assignee.is_active:
        raise BadRequestError("Assignee does not exist or is inactive", "INVALID_ASSIGNEE")
    return assignee


async def create_task(
    session: AsyncSession,
    user: User,
    project_id: uuid.UUID,
    data: TaskCreate,
    background: BackgroundTasks,
) -> Task:
    project = await project_service.get_project(session, user, project_id)
    if data.due_date is not None and data.due_date < utcnow():
        raise BadRequestError("Due date cannot be in the past", "DUE_DATE_IN_PAST")
    assignee = await _get_assignee(session, data.assignee_id) if data.assignee_id else None

    task = Task(**data.model_dump(), project_id=project.id, created_by=user.id)
    session.add(task)
    await session.commit()
    if assignee:
        background.add_task(notification_service.task_assigned, assignee.email, task.title)
    return task


async def list_project_tasks(
    session: AsyncSession, user: User, project_id: uuid.UUID, params: TaskQuery
) -> tuple[list[Task], int]:
    await project_service.get_project(session, user, project_id)
    return await task_repository.list_page(session, params, project_id=project_id)


async def list_my_tasks(
    session: AsyncSession, user: User, params: TaskQuery
) -> tuple[list[Task], int]:
    mine = params.model_copy(update={"assignee_id": user.id})
    return await task_repository.list_page(session, mine)


async def get_task(session: AsyncSession, user: User, task_id: uuid.UUID) -> Task:
    """Visible to the project owner, the assignee and admins; 404 for everyone else."""
    task = await task_repository.get(session, task_id)
    if task is None or not (
        project_service.can_manage(user, task.project) or task.assignee_id == user.id
    ):
        raise NotFoundError("Task not found", "TASK_NOT_FOUND")
    return task


async def _get_managed_task(session: AsyncSession, user: User, task_id: uuid.UUID) -> Task:
    task = await get_task(session, user, task_id)
    if not project_service.can_manage(user, task.project):
        raise ForbiddenError("Assignees can view this task but not change it", "TASK_READ_ONLY")
    return task


async def update_task(
    session: AsyncSession,
    user: User,
    task_id: uuid.UUID,
    data: TaskUpdate,
    background: BackgroundTasks,
) -> Task:
    task = await _get_managed_task(session, user, task_id)
    changes = data.model_dump(exclude_unset=True)

    new_assignee = None
    assignee_id = changes.get("assignee_id")
    if assignee_id is not None and assignee_id != task.assignee_id:
        new_assignee = await _get_assignee(session, assignee_id)
    completed = changes.get("status") == TaskStatus.DONE and task.status != TaskStatus.DONE

    for field, value in changes.items():
        setattr(task, field, value)

    recipients: set[str] = set()
    if completed:
        for user_id in (task.created_by, task.assignee_id):
            recipient = await user_repository.get(session, user_id) if user_id else None
            if recipient and recipient.is_active:
                recipients.add(recipient.email)
    await session.commit()

    if new_assignee:
        background.add_task(notification_service.task_assigned, new_assignee.email, task.title)
    for email in recipients:
        background.add_task(notification_service.task_completed, email, task.title)
    return task


async def delete_task(session: AsyncSession, user: User, task_id: uuid.UUID) -> None:
    task = await _get_managed_task(session, user, task_id)
    task.deleted_at = utcnow()
    await session.commit()
