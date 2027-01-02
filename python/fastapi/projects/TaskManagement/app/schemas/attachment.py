import uuid
from datetime import datetime

from app.schemas.common import ReadModel


class AttachmentRead(ReadModel):
    """`file_path` is internal and deliberately not exposed."""

    id: uuid.UUID
    file_name: str
    file_size: int
    content_type: str
    task_id: uuid.UUID
    uploaded_by: uuid.UUID
    created_at: datetime
