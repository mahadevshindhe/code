"""Emails sent through BackgroundTasks, after the response has gone out.

These are plain `def` functions, so Starlette runs them in a thread and SMTP never blocks
the event loop.
"""

import logging
import smtplib
from email.message import EmailMessage

from app.core.config import settings

logger = logging.getLogger(__name__)


def _send(to: str, subject: str, body: str) -> None:
    # shortcut: a failed email is logged, not retried; use a job queue if delivery must be certain.
    try:
        message = EmailMessage()
        message["From"] = settings.mail_from
        message["To"] = to
        message["Subject"] = " ".join(subject.split())  # headers cannot contain newlines
        message.set_content(body)

        if not settings.smtp_host:
            logger.info("SMTP disabled, email not sent", extra={"fields": {"subject": subject}})
            return
        with smtplib.SMTP(settings.smtp_host, settings.smtp_port, timeout=10) as smtp:
            if settings.smtp_starttls:
                smtp.starttls()
            if settings.smtp_user:
                smtp.login(settings.smtp_user, settings.smtp_password.get_secret_value())
            smtp.send_message(message)
        logger.info("Email sent", extra={"fields": {"subject": subject}})
    except Exception:
        logger.exception("Email could not be sent")


def task_assigned(to: str, title: str) -> None:
    _send(to, f"Task assigned to you: {title}", f'The task "{title}" was assigned to you.')


def task_completed(to: str, title: str) -> None:
    _send(to, f"Task completed: {title}", f'The task "{title}" was marked as done.')
