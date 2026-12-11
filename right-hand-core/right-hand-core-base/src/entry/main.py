"""FastAPI entry point for the Right-Hand AI plane."""

import logging
import threading
import uuid

from fastapi import FastAPI, Response
from fastapi.responses import JSONResponse
from pydantic import BaseModel, ValidationError

from graph.build import RunCancelled, run_task
from config.settings import Settings
from contracts.agent_api import ErrorResponse, HealthResponse, RunRequest, RunResponse, TaskStatus
from observability.logging import configure_logging
from skills.loader import Skill, list_skills

configure_logging()
_logger = logging.getLogger(__name__)
_settings = Settings()


class _RunState:
    def __init__(self) -> None:
        self.cancelled = False
        self.response: RunResponse | None = None
        self.lock = threading.Lock()

    def is_cancelled(self) -> bool:
        with self.lock:
            return self.cancelled


_runs: dict[str, _RunState] = {}


class SkillDescriptor(BaseModel):
    name: str
    version: int
    description: str


class SkillsResponse(BaseModel):
    skills: list[SkillDescriptor]


app = FastAPI(title=_settings.app_name)


@app.get("/health")
def health() -> HealthResponse:
    return HealthResponse(status="ok")


@app.get("/v1/skills")
def list_skill_versions() -> SkillsResponse:
    return SkillsResponse(skills=[_descriptor(skill) for skill in list_skills()])


@app.post("/v1/runs")
async def create_run(request: RunRequest) -> RunResponse:
    state = _runs.setdefault(str(request.taskId), _RunState())
    with state.lock:
        if state.response is not None:
            return state.response.model_copy(update={"replayed": True})
    try:
        operations = await run_task(request, _settings, is_cancelled=state.is_cancelled)
    except RunCancelled:
        response = _cancelled(request.taskId)
    except ValidationError:
        # A ValidationError renders its input values; log the failure code without the traceback.
        _logger.warning("run rejected taskId=%s code=AGENT_INVALID_INPUT", request.taskId)
        response = RunResponse(
            taskId=request.taskId,
            status=TaskStatus.FAILED,
            operations=[],
            error=ErrorResponse(code="AGENT_INVALID_INPUT", message="agent input invalid"),
            checkpoint=request.checkpoint,
        )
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
    with state.lock:
        if state.cancelled:
            response = _cancelled(request.taskId)
        state.response = response
    return response


@app.post(
    "/v1/runs/{task_id}/cancel",
    status_code=204,
    responses={
        404: {"model": ErrorResponse, "description": "unknown task id"},
        409: {"model": ErrorResponse, "description": "run already finished"},
    },
)
def cancel_run(task_id: uuid.UUID) -> Response:
    state = _runs.get(str(task_id))
    if state is None:
        return JSONResponse(status_code=404, content={"code": "AGENT_RUN_NOT_FOUND", "message": "run not found"})
    with state.lock:
        if state.response is not None:
            if state.response.status == TaskStatus.CANCELLED:
                return Response(status_code=204)
            return JSONResponse(
                status_code=409,
                content={"code": "RUN_NOT_CANCELLABLE", "message": "run already finished"},
            )
        state.cancelled = True
    return Response(status_code=204)


def _cancelled(task_id: uuid.UUID) -> RunResponse:
    return RunResponse(taskId=task_id, status=TaskStatus.CANCELLED, operations=[], replayed=False)


def _descriptor(skill: Skill) -> SkillDescriptor:
    return SkillDescriptor(name=skill.name, version=skill.version, description=skill.description)
