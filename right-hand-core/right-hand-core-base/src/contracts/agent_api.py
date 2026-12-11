"""与 contracts/openapi/agent-api.yaml v0.1.0 一一对应的 Pydantic 模型。"""

import uuid
from enum import StrEnum
from typing import Any, Literal

from pydantic import AwareDatetime, BaseModel, ConfigDict, Field


class ContractModel(BaseModel):
    model_config = ConfigDict(extra="forbid")


class TaskStatus(StrEnum):
    PENDING = "PENDING"
    RUNNING = "RUNNING"
    RETRYING = "RETRYING"
    SUCCEEDED = "SUCCEEDED"
    FAILED = "FAILED"


class OperationTarget(ContractModel):
    canvasId: uuid.UUID
    elementId: uuid.UUID | None = None


class Operation(ContractModel):
    operationId: uuid.UUID
    taskId: uuid.UUID
    type: str = Field(pattern=r"^[a-z][a-z0-9]*(\.[a-z][a-z0-9]*)+$")
    target: OperationTarget
    params: dict[str, Any]
    idempotencyKey: str = Field(min_length=8, max_length=128)
    canvasVersion: int = Field(ge=0)


class RunRequest(ContractModel):
    taskId: uuid.UUID
    canvasId: uuid.UUID
    canvasVersion: int = Field(ge=0)
    prompt: str = Field(min_length=1)
    options: dict[str, Any] | None = None


class ErrorResponse(ContractModel):
    code: str
    message: str
    traceId: str | None = None


class RunResponse(ContractModel):
    taskId: uuid.UUID
    status: TaskStatus
    operations: list[Operation]
    error: ErrorResponse | None = None


class HealthResponse(ContractModel):
    status: Literal["ok"]


class SseEventType(StrEnum):
    TASK_STATUS = "task.status"
    TASK_PROGRESS = "task.progress"
    TASK_RESULT = "task.result"
    TASK_ERROR = "task.error"


class SseTaskStatusData(ContractModel):
    taskId: uuid.UUID
    status: TaskStatus
    at: AwareDatetime | None = None


class SseTaskProgressData(ContractModel):
    taskId: uuid.UUID
    percent: float = Field(ge=0, le=100)
    message: str | None = None


class SseTaskResultData(ContractModel):
    taskId: uuid.UUID
    operations: list[Operation]


class SseTaskErrorData(ContractModel):
    taskId: uuid.UUID
    error: ErrorResponse
