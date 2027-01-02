from typing import Annotated, Generic, TypeVar

from pydantic import AfterValidator, BaseModel, ConfigDict, Field, StringConstraints

T = TypeVar("T")


def _reject_nul(value: str) -> str:
    if "\x00" in value:
        raise ValueError("must not contain NUL characters")  # PostgreSQL cannot store them
    return value


NoNul = AfterValidator(_reject_nul)
Title = Annotated[
    str, StringConstraints(strip_whitespace=True, min_length=1, max_length=200), NoNul
]
Description = Annotated[str, StringConstraints(max_length=10_000), NoNul]
SearchTerm = Annotated[str, StringConstraints(max_length=200), NoNul]


class ReadModel(BaseModel):
    model_config = ConfigDict(from_attributes=True)


class Pagination(BaseModel):
    limit: int = Field(default=10, ge=1, le=100)
    skip: int = Field(default=0, ge=0, le=1_000_000)


class Page(BaseModel, Generic[T]):
    items: list[T]
    total: int
    limit: int
    skip: int


class FieldError(BaseModel):
    field: str
    message: str


class ErrorResponse(BaseModel):
    detail: str
    error_code: str
    status_code: int
    errors: list[FieldError] | None = Field(
        default=None, description="Per-field problems, present only on 422 responses"
    )

    model_config = ConfigDict(
        json_schema_extra={
            "example": {
                "detail": "Task not found",
                "error_code": "TASK_NOT_FOUND",
                "status_code": 404,
            }
        }
    )
