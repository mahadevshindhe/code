import uuid
from typing import Annotated

from fastapi import APIRouter, BackgroundTasks, Query, status

from app.api.responses import errors
from app.core.dependencies import CurrentUser, SessionDep
from app.models import Project, Task
from app.schemas.common import Page, Pagination
from app.schemas.project import ProjectCreate, ProjectRead, ProjectUpdate
from app.schemas.task import TaskCreate, TaskQuery, TaskRead
from app.services import project_service, task_service

router = APIRouter(prefix="/projects", tags=["projects"])


@router.post("", response_model=ProjectRead, status_code=status.HTTP_201_CREATED)
async def create_project(data: ProjectCreate, user: CurrentUser, session: SessionDep) -> Project:
    return await project_service.create_project(session, user, data)


@router.get("", response_model=Page[ProjectRead])
async def list_projects(
    page: Annotated[Pagination, Query()], user: CurrentUser, session: SessionDep
) -> dict[str, object]:
    """Your own projects, newest first. Admins see every project."""
    items, total = await project_service.list_projects(session, user, page.limit, page.skip)
    return {"items": items, "total": total, "limit": page.limit, "skip": page.skip}


@router.get("/{project_id}", response_model=ProjectRead, responses=errors(404))
async def get_project(project_id: uuid.UUID, user: CurrentUser, session: SessionDep) -> Project:
    return await project_service.get_project(session, user, project_id)


@router.patch("/{project_id}", response_model=ProjectRead, responses=errors(404))
async def update_project(
    project_id: uuid.UUID, data: ProjectUpdate, user: CurrentUser, session: SessionDep
) -> Project:
    return await project_service.update_project(session, user, project_id, data)


@router.delete("/{project_id}", status_code=status.HTTP_204_NO_CONTENT, responses=errors(404))
async def delete_project(project_id: uuid.UUID, user: CurrentUser, session: SessionDep) -> None:
    """Soft delete the project; its tasks are no longer reachable."""
    await project_service.delete_project(session, user, project_id)


@router.post(
    "/{project_id}/tasks",
    response_model=TaskRead,
    status_code=status.HTTP_201_CREATED,
    tags=["tasks"],
    responses=errors(400, 404),
)
async def create_task(
    project_id: uuid.UUID,
    data: TaskCreate,
    user: CurrentUser,
    session: SessionDep,
    background: BackgroundTasks,
) -> Task:
    """Create a task. The assignee, if any, is emailed in the background."""
    return await task_service.create_task(session, user, project_id, data, background)


@router.get(
    "/{project_id}/tasks", response_model=Page[TaskRead], tags=["tasks"], responses=errors(404)
)
async def list_project_tasks(
    project_id: uuid.UUID,
    params: Annotated[TaskQuery, Query()],
    user: CurrentUser,
    session: SessionDep,
) -> dict[str, object]:
    items, total = await task_service.list_project_tasks(session, user, project_id, params)
    return {"items": items, "total": total, "limit": params.limit, "skip": params.skip}
