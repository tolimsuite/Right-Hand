"""FastAPI entry point for the Right-Hand AI plane."""

import logging
import uuid

from fastapi import FastAPI

from agent.graph.build import run_task
from config.settings import Settings
from contracts.agent_api import ErrorResponse, HealthResponse, RunRequest, RunResponse, TaskStatus
from observability.logging import configure_logging

configure_logging()
_logger = logging.getLogger(__name__)
_settings = Settings()
_runs: dict[uuid.UUID, RunResponse] = {}

app = FastAPI(title=_settings.app_name)


@app.get("/health")
def health() -> HealthResponse:
    return HealthResponse(status="ok")


@app.post("/v1/runs")
async def create_run(request: RunRequest) -> RunResponse:
    recorded = _runs.get(request.taskId)
    if recorded is not None:
        return recorded.model_copy(update={"replayed": True})
    try:
        operations = await run_task(request, _settings)
    except Exception:
        _logger.exception("run failed taskId=%s", request.taskId)
        response = RunResponse(
            taskId=request.taskId,
            status=TaskStatus.FAILED,
            operations=[],
            error=ErrorResponse(code="AGENT_FAILED", message="agent run failed"),
            checkpoint=request.checkpoint,
        )
    else:
        response = RunResponse(
            taskId=request.taskId,
            status=TaskStatus.SUCCEEDED,
            operations=operations,
            checkpoint=request.checkpoint,
        )
    _runs[request.taskId] = response
    return response
