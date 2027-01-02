import uuid
from datetime import UTC, datetime, timedelta
from typing import Any, Literal

import bcrypt
import jwt
from starlette.concurrency import run_in_threadpool

from app.core.config import settings
from app.core.exceptions import UnauthorizedError

ALGORITHM = "HS256"
BCRYPT_ROUNDS = 12

TokenType = Literal["access", "refresh"]


# bcrypt is deliberately slow, so it runs in a thread to keep the event loop free.
async def hash_password(password: str) -> str:
    hashed = await run_in_threadpool(
        bcrypt.hashpw, password.encode(), bcrypt.gensalt(rounds=BCRYPT_ROUNDS)
    )
    return hashed.decode()


async def verify_password(password: str, hashed: str) -> bool:
    return await run_in_threadpool(bcrypt.checkpw, password.encode(), hashed.encode())


def create_token(
    user_id: uuid.UUID, token_type: TokenType, lifetime: timedelta, jti: uuid.UUID | None = None
) -> str:
    now = datetime.now(UTC)
    claims = {
        "sub": str(user_id),
        "type": token_type,
        "jti": str(jti or uuid.uuid4()),
        "iat": now,
        "exp": now + lifetime,
    }
    return jwt.encode(claims, settings.secret_key.get_secret_value(), algorithm=ALGORITHM)


def decode_token(token: str, expected_type: TokenType) -> dict[str, Any]:
    try:
        claims: dict[str, Any] = jwt.decode(
            token,
            settings.secret_key.get_secret_value(),
            algorithms=[ALGORITHM],
            options={"require": ["sub", "type", "jti", "exp"]},
        )
    except jwt.InvalidTokenError as exc:
        raise UnauthorizedError("Invalid or expired token", "INVALID_TOKEN") from exc
    if claims["type"] != expected_type:
        raise UnauthorizedError("Invalid or expired token", "INVALID_TOKEN")
    return claims
