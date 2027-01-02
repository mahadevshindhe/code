import enum
import uuid
from datetime import datetime

from pydantic import AwareDatetime, BaseModel, ConfigDict, Field

from app.models import TaskPriority, TaskStatus
from app.schemas.common import Description, Pagination, ReadModel, SearchTerm, Title


class TaskCreate(BaseModel):
    title: Title
    description: Description | None = None
    status: TaskStatus = TaskStatus.TODO
    priority: TaskPriority = TaskPriority.MEDIUM
    due_date: AwareDatetime | None = Field(
        default=None, description="ISO 8601 with a UTC offset; must not be in the past"
    )
    assignee_id: uuid.UUID | None = None

    model_config = ConfigDict(
        json_schema_extra={
            "example": {
                "title": "Design landing page",
                "description": "Desktop and mobile layouts",
                "priority": "high",
                "due_date": "2030-01-31T17:00:00Z",
            }
        }
    )


class TaskUpdate(BaseModel):
    # Fields may be omitted; those typed without None reject an explicit null.
    title: Title = None  # type: ignore[assignment]
    description: Description | None = None
    status: TaskStatus = None  # type: ignore[assignment]
    priority: TaskPriority = None  # type: ignore[assignment]
    due_date: AwareDatetime | None = None
    assignee_id: uuid.UUID | None = Field(default=None, description="null unassigns the task")

    model_config = ConfigDict(
        json_schema_extra={"example": {"status": "in_progress", "priority": "critical"}}
    )


class TaskSort(enum.StrEnum):
    CREATED_AT = "created_at"
    DUE_DATE = "due_date"
    PRIORITY = "priority"


class SortOrder(enum.StrEnum):
    ASC = "asc"
    DESC = "desc"


class TaskQuery(Pagination):
    status: TaskStatus | None = None
    priority: TaskPriority | None = None
    assignee_id: uuid.UUID | None = None
    due_after: AwareDatetime | None = Field(default=None, description="Due at or after this time")
    due_before: AwareDatetime | None = Field(default=None, description="Due at or before this time")
    search: SearchTerm | None = Field(default=None, description="Title keyword")
    sort_by: TaskSort = TaskSort.CREATED_AT
    order: SortOrder = SortOrder.DESC


class TaskRead(ReadModel):
    id: uuid.UUID
    title: str
    description: str | None
    status: TaskStatus
    priority: TaskPriority
    due_date: datetime | None
    project_id: uuid.UUID
    assignee_id: uuid.UUID | None
    created_by: uuid.UUID
    created_at: datetime
    updated_at: datetime
