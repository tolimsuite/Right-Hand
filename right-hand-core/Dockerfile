FROM python:3.11-slim
ENV PYTHONUNBUFFERED=1 PIP_NO_CACHE_DIR=1
WORKDIR /app
RUN pip install "fastapi>=0.115" "pydantic>=2.9" "pydantic-settings>=2.6" "uvicorn[standard]>=0.30" \
    "langgraph>=1.0" "httpx>=0.27" "websockets>=14.0"
COPY right-hand-core-base/src /app/right-hand-core-base/src
COPY right-hand-core-agent/src /app/right-hand-core-agent/src
COPY right-hand-core-memory/src /app/right-hand-core-memory/src
COPY right-hand-core-inference/src /app/right-hand-core-inference/src
ENV PYTHONPATH=/app/right-hand-core-base/src:/app/right-hand-core-agent/src:/app/right-hand-core-memory/src:/app/right-hand-core-inference/src
RUN mkdir -p /app/data
EXPOSE 8000
CMD ["uvicorn", "entry.main:app", "--host", "0.0.0.0", "--port", "8000"]
