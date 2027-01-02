import uuid
from datetime import datetime

from pydantic import BaseModel, ConfigDict
from pydantic.config import JsonDict

from app.schemas.common import Description, ReadModel, Title

_EXAMPLE: JsonDict = {
    "title": "Website relaunch",
    "description": "Everything needed for the Q1 launch",
}


class ProjectCreate(BaseModel):
    title: Title
    description: Description | None = None

    model_config = ConfigDict(json_schema_extra={"example": _EXAMPLE})


class ProjectUpdate(BaseModel):
    # Fields may be omitted; those typed without None reject an explicit null.
    title: Title = None  # type: ignore[assignment]
    description: Description | None = None

    model_config = ConfigDict(json_schema_extra={"example": _EXAMPLE})


class ProjectRead(ReadModel):
    id: uuid.UUID
    title: str
    description: str | None
    owner_id: uuid.UUID
    created_at: datetime
    updated_at: datetime
