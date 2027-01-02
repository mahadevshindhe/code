import uuid
from typing import Annotated

from fastapi import APIRouter, Depends, Query

from app.api.responses import errors
from app.core.dependencies import AdminUser, SessionDep, require_admin
from app.models import User
from app.schemas.common import Page, Pagination
from app.schemas.user import UserRead, UserRoleUpdate, UserStatusUpdate
from app.services import user_service

router = APIRouter(prefix="/admin/users", tags=["admin"], dependencies=[Depends(require_admin)])


@router.get("", response_model=Page[UserRead])
async def list_users(
    page: Annotated[Pagination, Query()], session: SessionDep
) -> dict[str, object]:
    items, total = await user_service.list_users(session, page.limit, page.skip)
    return {"items": items, "total": total, "limit": page.limit, "skip": page.skip}


@router.get("/{user_id}", response_model=UserRead, responses=errors(404))
async def get_user(user_id: uuid.UUID, session: SessionDep) -> User:
    return await user_service.get_user(session, user_id)


@router.patch("/{user_id}/status", response_model=UserRead, responses=errors(400, 404))
async def set_user_status(
    user_id: uuid.UUID, data: UserStatusUpdate, admin: AdminUser, session: SessionDep
) -> User:
    """Activate or deactivate a user. Deactivating locks them out immediately."""
    return await user_service.set_active(session, admin, user_id, data.is_active)


@router.patch("/{user_id}/role", response_model=UserRead, responses=errors(400, 404))
async def set_user_role(
    user_id: uuid.UUID, data: UserRoleUpdate, admin: AdminUser, session: SessionDep
) -> User:
    return await user_service.set_role(session, admin, user_id, data.role)
