# https://fastapi.tiangolo.com/deployment/docker/
# Runs one lesson: docker build --build-arg LESSON=tutorial/01_first_steps.py -t lesson .
FROM python:3.12-slim
WORKDIR /code
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY tutorial tutorial
COPY advanced advanced
ARG LESSON=tutorial/01_first_steps.py
ENV LESSON=$LESSON
CMD ["sh", "-c", "exec fastapi run \"$LESSON\" --port 8000"]
