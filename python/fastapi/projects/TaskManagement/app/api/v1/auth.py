from fastapi import APIRouter, Depends, status

from app.api.responses import errors
from app.core.dependencies import CurrentUser, SessionDep
from app.core.rate_limit import limit_auth_requests
from app.models import User
from app.schemas.user import (
    ChangePasswordRequest,
    LoginRequest,
    ProfileUpdate,
    RefreshRequest,
    RegisterRequest,
    TokenPair,
    UserRead,
)
from app.services import auth_service

router = APIRouter(prefix="/auth", tags=["auth"])

rate_limited = [Depends(limit_auth_requests)]


@router.post(
    "/register",
    response_model=UserRead,
    status_code=status.HTTP_201_CREATED,
    dependencies=rate_limited,
    responses=errors(409, 429),
)
async def register(data: RegisterRequest, session: SessionDep) -> User:
    return await auth_service.register(session, data)


@router.post("/login", dependencies=rate_limited, responses=errors(401, 403, 429))
async def login(data: LoginRequest, session: SessionDep) -> TokenPair:
    return await auth_service.login(session, data)


@router.post("/refresh", dependencies=rate_limited, responses=errors(401, 429))
async def refresh(data: RefreshRequest, session: SessionDep) -> TokenPair:
    """Swap a refresh token for a new pair. Each refresh token works once."""
    return await auth_service.refresh(session, data.refresh_token)


@router.post("/logout", status_code=status.HTTP_204_NO_CONTENT, responses=errors(401, 403))
async def logout(data: RefreshRequest, user: CurrentUser, session: SessionDep) -> None:
    """Revoke the refresh token. The access token stays valid until it expires."""
    await auth_service.logout(session, user, data.refresh_token)


@router.get("/me", response_model=UserRead, responses=errors(401, 403))
async def get_profile(user: CurrentUser) -> User:
    return user


@router.patch("/me", response_model=UserRead, responses=errors(401, 403, 409))
async def update_profile(data: ProfileUpdate, user: CurrentUser, session: SessionDep) -> User:
    return await auth_service.update_profile(session, user, data)


@router.post(
    "/change-password",
    status_code=status.HTTP_204_NO_CONTENT,
    dependencies=rate_limited,
    responses=errors(400, 401, 403, 429),
)
async def change_password(
    data: ChangePasswordRequest, user: CurrentUser, session: SessionDep
) -> None:
    """Change the password and revoke every refresh token of this user."""
    await auth_service.change_password(session, user, data)
