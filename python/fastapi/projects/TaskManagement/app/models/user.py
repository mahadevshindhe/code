import enum

from sqlalchemy import String
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, UpdatedAtMixin, enum_type


class UserRole(enum.StrEnum):
    USER = "user"
    ADMIN = "admin"


class User(UpdatedAtMixin, Base):
    __tablename__ = "users"

    name: Mapped[str] = mapped_column(String(100))
    email: Mapped[str] = mapped_column(String(255), unique=True, index=True)
    hashed_password: Mapped[str]
    role: Mapped[UserRole] = mapped_column(enum_type(UserRole, "user_role"), default=UserRole.USER)
    is_active: Mapped[bool] = mapped_column(default=True)
