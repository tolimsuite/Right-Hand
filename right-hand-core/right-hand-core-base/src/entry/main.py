"""FastAPI entry point for the Right-Hand AI plane."""

import logging
import uuid

from fastapi import FastAPI
from pydantic import BaseModel, ValidationError

from graph.build import run_task
from config.settings import Settings
from contracts.agent_api import ErrorResponse, HealthResponse, RunRequest, RunResponse, TaskStatus
from observability.logging import configure_logging
from skills.loader import Skill, list_skills

configure_logging()
_logger = logging.getLogger(__name__)
_settings = Settings()
_runs: dict[uuid.UUID, RunResponse] = {}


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
    recorded = _runs.get(request.taskId)
    if recorded is not None:
        return recorded.model_copy(update={"replayed": True})
    try:
        operations = await run_task(request, _settings)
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
    _runs[request.taskId] = response
    return response


def _descriptor(skill: Skill) -> SkillDescriptor:
    return SkillDescriptor(name=skill.name, version=skill.version, description=skill.description)
