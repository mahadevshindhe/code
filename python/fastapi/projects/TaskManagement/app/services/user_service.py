import uuid

from sqlalchemy.ext.asyncio import AsyncSession

from app.core.exceptions import BadRequestError, NotFoundError
from app.models import User, UserRole
from app.repositories import refresh_token_repository, user_repository


async def get_user(session: AsyncSession, user_id: uuid.UUID) -> User:
    user = await user_repository.get(session, user_id)
    if user is None:
        raise NotFoundError("User not found", "USER_NOT_FOUND")
    return user


async def _get_other_user(session: AsyncSession, admin: User, user_id: uuid.UUID) -> User:
    if user_id == admin.id:  # otherwise the last admin could lock everyone out
        raise BadRequestError("Admins cannot change their own account", "CANNOT_MODIFY_SELF")
    return await get_user(session, user_id)


async def set_active(
    session: AsyncSession, admin: User, user_id: uuid.UUID, is_active: bool
) -> User:
    user = await _get_other_user(session, admin, user_id)
    user.is_active = is_active
    if not is_active:
        await refresh_token_repository.revoke_all(session, user.id)
    await session.commit()
    return user


async def set_role(session: AsyncSession, admin: User, user_id: uuid.UUID, role: UserRole) -> User:
    user = await _get_other_user(session, admin, user_id)
    user.role = role
    await session.commit()
    return user


async def list_users(session: AsyncSession, limit: int, skip: int) -> tuple[list[User], int]:
    return await user_repository.list_page(session, limit, skip)
