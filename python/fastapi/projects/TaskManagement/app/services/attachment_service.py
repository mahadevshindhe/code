import shutil
import uuid
from pathlib import Path, PureWindowsPath

from fastapi import UploadFile
from sqlalchemy.ext.asyncio import AsyncSession
from starlette.concurrency import run_in_threadpool

from app.core.config import settings
from app.core.exceptions import BadRequestError, ForbiddenError, NotFoundError
from app.models import Attachment, User, UserRole
from app.repositories import attachment_repository
from app.services import task_service

MAX_FILE_SIZE = 10 * 1024 * 1024

# The served content type comes from the extension, never from the client's header.
CONTENT_TYPES = {
    ".pdf": "application/pdf",
    ".png": "image/png",
    ".jpg": "image/jpeg",
    ".jpeg": "image/jpeg",
    ".docx": "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    ".xlsx": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    ".txt": "text/plain",
}


def _save(upload: UploadFile, target: Path) -> None:
    target.parent.mkdir(parents=True, exist_ok=True)
    with target.open("wb") as out:
        shutil.copyfileobj(upload.file, out)


async def add_attachment(
    session: AsyncSession, user: User, task_id: uuid.UUID, upload: UploadFile
) -> Attachment:
    task = await task_service.get_task(session, user, task_id)

    # PureWindowsPath splits on both / and \, so no directory part survives.
    name = PureWindowsPath(upload.filename or "").name.replace("\x00", "")
    extension = PureWindowsPath(name).suffix.lower()
    if extension not in CONTENT_TYPES:
        allowed = ", ".join(ext.lstrip(".") for ext in CONTENT_TYPES)
        raise BadRequestError(f"File type not allowed. Allowed: {allowed}", "FILE_TYPE_NOT_ALLOWED")
    # shortcut: the body is already spooled to temp disk here, cap request size at the proxy too.
    size = upload.size or 0
    if size > MAX_FILE_SIZE:
        raise BadRequestError("File is larger than 10 MB", "FILE_TOO_LARGE")

    stored_name = f"{uuid.uuid4()}{extension}"
    path = settings.upload_dir / stored_name
    attachment = Attachment(
        file_name=name,
        file_path=stored_name,
        file_size=size,
        content_type=CONTENT_TYPES[extension],
        task_id=task.id,
        uploaded_by=user.id,
    )
    try:
        await run_in_threadpool(_save, upload, path)
        session.add(attachment)
        await session.commit()
    except BaseException:
        path.unlink(missing_ok=True)
        raise
    return attachment


async def list_attachments(
    session: AsyncSession, user: User, task_id: uuid.UUID, limit: int, skip: int
) -> tuple[list[Attachment], int]:
    await task_service.get_task(session, user, task_id)
    return await attachment_repository.list_page(session, task_id, limit, skip)


async def get_attachment(
    session: AsyncSession, user: User, task_id: uuid.UUID, attachment_id: uuid.UUID
) -> Attachment:
    await task_service.get_task(session, user, task_id)
    attachment = await attachment_repository.get(session, task_id, attachment_id)
    if attachment is None:
        raise NotFoundError("Attachment not found", "ATTACHMENT_NOT_FOUND")
    return attachment


async def get_attachment_file(
    session: AsyncSession, user: User, task_id: uuid.UUID, attachment_id: uuid.UUID
) -> tuple[Attachment, Path]:
    attachment = await get_attachment(session, user, task_id, attachment_id)
    path = settings.upload_dir / attachment.file_path
    if not path.is_file():
        raise NotFoundError("Attachment file is missing", "ATTACHMENT_FILE_MISSING")
    return attachment, path


async def delete_attachment(
    session: AsyncSession, user: User, task_id: uuid.UUID, attachment_id: uuid.UUID
) -> None:
    attachment = await get_attachment(session, user, task_id, attachment_id)
    if attachment.uploaded_by != user.id and user.role != UserRole.ADMIN:
        raise ForbiddenError("Only the uploader can delete this attachment", "NOT_UPLOADER")
    path = settings.upload_dir / attachment.file_path
    await session.delete(attachment)
    await session.commit()
    path.unlink(missing_ok=True)
