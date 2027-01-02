FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /srv

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY pyproject.toml alembic.ini ./
COPY migrations migrations
COPY app app

RUN useradd --system app && mkdir uploads && chown app uploads
USER app

EXPOSE 8000
CMD ["fastapi", "run", "app/main.py", "--port", "8000"]
