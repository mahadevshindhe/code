import uuid
from datetime import timedelta

from sqlalchemy.exc import IntegrityError
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import settings
from app.core.exceptions import BadRequestError, ConflictError, ForbiddenError, UnauthorizedError
from app.core.security import create_token, decode_token, hash_password, verify_password
from app.db.base import utcnow
from app.models import RefreshToken, User
from app.repositories import refresh_token_repository, user_repository
from app.schemas.user import (
    ChangePasswordRequest,
    LoginRequest,
    ProfileUpdate,
    RegisterRequest,
    TokenPair,
)

# Checked when the email is unknown, so response time does not reveal which emails exist.
_DUMMY_HASH = "$2b$12$1J1cV812gX1/EwfpoIeY5.mGv1bXWg1cONu7xwgI339hbRb.TIpZ."


async def _commit_unique_email(session: AsyncSession) -> None:
    try:
        await session.commit()
    except IntegrityError as exc:
        raise ConflictError("Email is already registered", "EMAIL_ALREADY_EXISTS") from exc


async def register(session: AsyncSession, data: RegisterRequest) -> User:
    user = User(
        name=data.name, email=data.email, hashed_password=await hash_password(data.password)
    )
    session.add(user)
    await _commit_unique_email(session)
    return user


async def _issue_tokens(session: AsyncSession, user_id: uuid.UUID) -> TokenPair:
    access_lifetime = timedelta(minutes=settings.access_token_expire_minutes)
    refresh_lifetime = timedelta(days=settings.refresh_token_expire_days)
    record = RefreshToken(id=uuid.uuid4(), user_id=user_id, expires_at=utcnow() + refresh_lifetime)
    session.add(record)
    await session.commit()
    return TokenPair(
        access_token=create_token(user_id, "access", access_lifetime),
        refresh_token=create_token(user_id, "refresh", refresh_lifetime, jti=record.id),
        expires_in=int(access_lifetime.total_seconds()),
    )


async def login(session: AsyncSession, data: LoginRequest) -> TokenPair:
    user = await user_repository.get_by_email(session, data.email)
    password_ok = await verify_password(
        data.password, user.hashed_password if user else _DUMMY_HASH
    )
    if user is None or not password_ok:
        raise UnauthorizedError("Incorrect email or password", "INVALID_CREDENTIALS")
    if not user.is_active:
        raise ForbiddenError("Account is deactivated", "ACCOUNT_DEACTIVATED")
    return await _issue_tokens(session, user.id)


async def refresh(session: AsyncSession, refresh_token: str) -> TokenPair:
    claims = decode_token(refresh_token, "refresh")
    user_id = uuid.UUID(claims["sub"])
    if not await refresh_token_repository.revoke(session, uuid.UUID(claims["jti"])):
        # A rotated token came back: it may be stolen, so end every session of this user.
        await refresh_token_repository.revoke_all(session, user_id)
        await session.commit()
        raise UnauthorizedError("Refresh token is no longer valid", "TOKEN_REVOKED")
    return await _issue_tokens(session, user_id)


async def logout(session: AsyncSession, user: User, refresh_token: str) -> None:
    claims = decode_token(refresh_token, "refresh")
    if claims["sub"] != str(user.id):
        raise UnauthorizedError("Invalid or expired token", "INVALID_TOKEN")
    await refresh_token_repository.revoke(session, uuid.UUID(claims["jti"]))
    await session.commit()


async def update_profile(session: AsyncSession, user: User, data: ProfileUpdate) -> User:
    for field, value in data.model_dump(exclude_unset=True).items():
        setattr(user, field, value)
    await _commit_unique_email(session)
    return user


async def change_password(session: AsyncSession, user: User, data: ChangePasswordRequest) -> None:
    if not await verify_password(data.old_password, user.hashed_password):
        raise BadRequestError("Old password is incorrect", "INCORRECT_PASSWORD")
    user.hashed_password = await hash_password(data.new_password)
    await refresh_token_repository.revoke_all(session, user.id)
    await session.commit()
