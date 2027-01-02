import uuid

from sqlalchemy.ext.asyncio import AsyncSession

from app.core.exceptions import NotFoundError
from app.db.base import utcnow
from app.models import Project, User, UserRole
from app.repositories import project_repository
from app.schemas.project import ProjectCreate, ProjectUpdate


def can_manage(user: User, project: Project) -> bool:
    return user.role == UserRole.ADMIN or project.owner_id == user.id


async def create_project(session: AsyncSession, user: User, data: ProjectCreate) -> Project:
    project = Project(**data.model_dump(), owner_id=user.id)
    session.add(project)
    await session.commit()
    return project


async def list_projects(
    session: AsyncSession, user: User, limit: int, skip: int
) -> tuple[list[Project], int]:
    owner_id = None if user.role == UserRole.ADMIN else user.id
    return await project_repository.list_page(session, owner_id, limit, skip)


async def get_project(session: AsyncSession, user: User, project_id: uuid.UUID) -> Project:
    project = await project_repository.get(session, project_id)
    if project is None or not can_manage(user, project):
        raise NotFoundError("Project not found", "PROJECT_NOT_FOUND")
    return project


async def update_project(
    session: AsyncSession, user: User, project_id: uuid.UUID, data: ProjectUpdate
) -> Project:
    project = await get_project(session, user, project_id)
    for field, value in data.model_dump(exclude_unset=True).items():
        setattr(project, field, value)
    await session.commit()
    return project


async def delete_project(session: AsyncSession, user: User, project_id: uuid.UUID) -> None:
    """Soft delete; the project's tasks disappear with it because reads join on it."""
    project = await get_project(session, user, project_id)
    project.deleted_at = utcnow()
    await session.commit()
