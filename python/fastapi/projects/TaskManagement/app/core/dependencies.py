import uuid
from typing import Annotated

from fastapi import Depends
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.exceptions import ForbiddenError, UnauthorizedError
from app.core.security import decode_token
from app.db.session import get_session
from app.models import User, UserRole
from app.repositories import user_repository

SessionDep = Annotated[AsyncSession, Depends(get_session)]

_bearer = HTTPBearer(auto_error=False, description="Access token from POST /api/v1/auth/login")


async def get_current_user(
    session: SessionDep,
    credentials: Annotated[HTTPAuthorizationCredentials | None, Depends(_bearer)],
) -> User:
    if credentials is None:
        raise UnauthorizedError("Not authenticated", "NOT_AUTHENTICATED")
    claims = decode_token(credentials.credentials, "access")
    user = await user_repository.get(session, uuid.UUID(claims["sub"]))
    if user is None:
        raise UnauthorizedError("Invalid or expired token", "INVALID_TOKEN")
    if not user.is_active:
        raise ForbiddenError("Account is deactivated", "ACCOUNT_DEACTIVATED")
    return user


CurrentUser = Annotated[User, Depends(get_current_user)]


async def require_admin(user: CurrentUser) -> User:
    if user.role != UserRole.ADMIN:
        raise ForbiddenError("Admin role required", "ADMIN_REQUIRED")
    return user


AdminUser = Annotated[User, Depends(require_admin)]
