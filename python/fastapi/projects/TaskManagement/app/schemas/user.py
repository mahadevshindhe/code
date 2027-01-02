import uuid
from datetime import datetime
from typing import Annotated

from pydantic import (
    AfterValidator,
    BaseModel,
    ConfigDict,
    EmailStr,
    Field,
    StringConstraints,
)

from app.models import UserRole
from app.schemas.common import NoNul, ReadModel

Name = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=100), NoNul]
Email = Annotated[EmailStr, Field(max_length=255), AfterValidator(str.lower)]


def _fits_bcrypt(password: str) -> str:
    if len(password.encode()) > 72:
        raise ValueError("must be at most 72 bytes")  # bcrypt's input limit
    return password


NewPassword = Annotated[str, Field(min_length=8), AfterValidator(_fits_bcrypt)]
Password = Annotated[str, AfterValidator(_fits_bcrypt)]


class RegisterRequest(BaseModel):
    name: Name
    email: Email
    password: NewPassword

    model_config = ConfigDict(
        json_schema_extra={
            "example": {"name": "Asha Rao", "email": "asha@example.com", "password": "S3cret-pass"}
        }
    )


class LoginRequest(BaseModel):
    email: Email
    password: Password

    model_config = ConfigDict(
        json_schema_extra={"example": {"email": "asha@example.com", "password": "S3cret-pass"}}
    )


class RefreshRequest(BaseModel):
    refresh_token: str


class ChangePasswordRequest(BaseModel):
    old_password: Password
    new_password: NewPassword


class TokenPair(BaseModel):
    access_token: str
    refresh_token: str
    token_type: str = "bearer"  # noqa: S105
    expires_in: int = Field(description="Access token lifetime in seconds")


# Update schemas: a field may be omitted, but an explicit null is rejected.
class ProfileUpdate(BaseModel):
    name: Name = None  # type: ignore[assignment]
    email: Email = None  # type: ignore[assignment]

    model_config = ConfigDict(json_schema_extra={"example": {"name": "Asha R."}})


class UserStatusUpdate(BaseModel):
    is_active: bool


class UserRoleUpdate(BaseModel):
    role: UserRole


class UserRead(ReadModel):
    id: uuid.UUID
    name: str
    email: str
    role: UserRole
    is_active: bool
    created_at: datetime
    updated_at: datetime
