import uuid
from typing import Annotated

from fastapi import APIRouter, BackgroundTasks, Query, UploadFile, status
from fastapi.responses import FileResponse

from app.api.responses import errors
from app.core.dependencies import CurrentUser, SessionDep
from app.models import Attachment, Task
from app.schemas.attachment import AttachmentRead
from app.schemas.common import Page, Pagination
from app.schemas.task import TaskQuery, TaskRead, TaskUpdate
from app.services import attachment_service, task_service

router = APIRouter(prefix="/tasks")


@router.get("/my", response_model=Page[TaskRead], tags=["tasks"])
async def list_my_tasks(
    params: Annotated[TaskQuery, Query()], user: CurrentUser, session: SessionDep
) -> dict[str, object]:
    """Tasks assigned to you, in any project. `assignee_id` is ignored here."""
    items, total = await task_service.list_my_tasks(session, user, params)
    return {"items": items, "total": total, "limit": params.limit, "skip": params.skip}


@router.get("/{task_id}", response_model=TaskRead, tags=["tasks"], responses=errors(404))
async def get_task(task_id: uuid.UUID, user: CurrentUser, session: SessionDep) -> Task:
    return await task_service.get_task(session, user, task_id)


@router.patch("/{task_id}", response_model=TaskRead, tags=["tasks"], responses=errors(400, 404))
async def update_task(
    task_id: uuid.UUID,
    data: TaskUpdate,
    user: CurrentUser,
    session: SessionDep,
    background: BackgroundTasks,
) -> Task:
    """Update a task. A new assignee, or completing the task, triggers a background email."""
    return await task_service.update_task(session, user, task_id, data, background)


@router.delete(
    "/{task_id}", status_code=status.HTTP_204_NO_CONTENT, tags=["tasks"], responses=errors(404)
)
async def delete_task(task_id: uuid.UUID, user: CurrentUser, session: SessionDep) -> None:
    await task_service.delete_task(session, user, task_id)


@router.post(
    "/{task_id}/attachments",
    response_model=AttachmentRead,
    status_code=status.HTTP_201_CREATED,
    tags=["attachments"],
    responses=errors(400, 404),
)
async def upload_attachment(
    task_id: uuid.UUID, file: UploadFile, user: CurrentUser, session: SessionDep
) -> Attachment:
    """Upload a pdf, png, jpg, jpeg, docx, xlsx or txt file of up to 10 MB."""
    return await attachment_service.add_attachment(session, user, task_id, file)


@router.get(
    "/{task_id}/attachments",
    response_model=Page[AttachmentRead],
    tags=["attachments"],
    responses=errors(404),
)
async def list_attachments(
    task_id: uuid.UUID,
    page: Annotated[Pagination, Query()],
    user: CurrentUser,
    session: SessionDep,
) -> dict[str, object]:
    items, total = await attachment_service.list_attachments(
        session, user, task_id, page.limit, page.skip
    )
    return {"items": items, "total": total, "limit": page.limit, "skip": page.skip}


@router.get(
    "/{task_id}/attachments/{attachment_id}",
    response_class=FileResponse,
    tags=["attachments"],
    responses=errors(404),
)
async def download_attachment(
    task_id: uuid.UUID, attachment_id: uuid.UUID, user: CurrentUser, session: SessionDep
) -> FileResponse:
    attachment, path = await attachment_service.get_attachment_file(
        session, user, task_id, attachment_id
    )
    return FileResponse(
        path,
        media_type=attachment.content_type,
        filename=attachment.file_name,
        headers={"X-Content-Type-Options": "nosniff"},
    )


@router.delete(
    "/{task_id}/attachments/{attachment_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    tags=["attachments"],
    responses=errors(404),
)
async def delete_attachment(
    task_id: uuid.UUID, attachment_id: uuid.UUID, user: CurrentUser, session: SessionDep
) -> None:
    await attachment_service.delete_attachment(session, user, task_id, attachment_id)
