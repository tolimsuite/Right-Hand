"""与 contracts/openapi/apis_api_agent_v1.json v1.9.0 一一对应的 Pydantic 模型。"""

import uuid
from enum import StrEnum
from typing import Any, Literal, Self

from pydantic import AwareDatetime, BaseModel, ConfigDict, Field, model_validator


class ContractModel(BaseModel):
    model_config = ConfigDict(extra="forbid")


class TaskStatus(StrEnum):
    PENDING = "PENDING"
    RUNNING = "RUNNING"
    RETRYING = "RETRYING"
    SUCCEEDED = "SUCCEEDED"
    FAILED = "FAILED"
    CANCELLED = "CANCELLED"


class OperationTarget(ContractModel):
    canvasId: uuid.UUID
    elementId: uuid.UUID | None = None


class FieldPrecondition(ContractModel):
    path: str = Field(pattern=r"^[a-zA-Z][a-zA-Z0-9_.\[\]-]*$")
    expected: Any


class OperationPreconditions(ContractModel):
    snapshotHash: str | None = None
    fields: list[FieldPrecondition] | None = Field(default=None, min_length=1)

    @model_validator(mode="after")
    def require_any_condition(self) -> Self:
        if self.snapshotHash is None and not self.fields:
            raise ValueError("at least one precondition is required")
        return self


class Operation(ContractModel):
    operationId: uuid.UUID
    taskId: uuid.UUID
    type: str = Field(pattern=r"^[a-z][a-z0-9]*(\.[a-z][a-z0-9]*)+$")
    target: OperationTarget
    params: dict[str, Any]
    preconditions: OperationPreconditions | None = None
    idempotencyKey: str = Field(min_length=8, max_length=128)
    canvasVersion: int = Field(ge=0)


class CheckpointArtifact(ContractModel):
    uri: str = Field(min_length=1)
    sha256: str = Field(pattern=r"^[a-f0-9]{64}$")
    sizeBytes: int | None = Field(default=None, ge=0)


class TaskCheckpoint(ContractModel):
    providerTaskIds: list[str]
    artifacts: list[CheckpointArtifact]
    resumeToken: str | None = None
    updatedAt: AwareDatetime


class RunRequest(ContractModel):
    taskId: uuid.UUID
    canvasId: uuid.UUID
    canvasVersion: int = Field(ge=0)
    prompt: str = Field(min_length=1)
    options: dict[str, Any] | None = None
    checkpoint: TaskCheckpoint | None = None


class ErrorResponse(ContractModel):
    code: str
    message: str
    traceId: str | None = None


class RunResponse(ContractModel):
    taskId: uuid.UUID
    status: TaskStatus
    operations: list[Operation]
    error: ErrorResponse | None = None
    replayed: bool = False
    checkpoint: TaskCheckpoint | None = None


class RunDeltaEvent(ContractModel):
    taskId: uuid.UUID
    seq: int = Field(ge=1)
    channel: Literal["plan", "text"]
    delta: str = Field(min_length=1)


class ToolApprovalStatus(StrEnum):
    PENDING = "PENDING"
    APPROVED = "APPROVED"
    REJECTED = "REJECTED"


class ToolApprovalView(ContractModel):
    taskId: uuid.UUID
    token: str = Field(min_length=1)
    tool: str = Field(min_length=1)
    argumentsDigest: str = Field(min_length=1)
    status: ToolApprovalStatus
    createdAt: AwareDatetime
    decidedAt: AwareDatetime | None = None


class AutomationCreateRequest(ContractModel):
    name: str = Field(pattern=r"^[a-z][a-z0-9_.-]*$")
    cron: str = Field(min_length=1)
    prompt: str = Field(min_length=1)
    enabled: bool = True


class AutomationView(ContractModel):
    name: str
    cron: str
    prompt: str
    enabled: bool


class AutomationListResponse(ContractModel):
    automations: list[AutomationView]


class AutomationRunResponse(ContractModel):
    name: str
    ranAt: AwareDatetime


class SessionView(ContractModel):
    sessionId: str = Field(min_length=1)
    title: str
    enabled: bool
    updatedAt: AwareDatetime


class SteeringRequest(ContractModel):
    text: str = Field(min_length=1)


class SteeringNoteView(ContractModel):
    sessionId: str = Field(min_length=1)
    text: str = Field(min_length=1)
    enqueuedAt: AwareDatetime


class KernelChatRequest(ContractModel):
    sessionId: str = Field(min_length=1)
    prompt: str = Field(min_length=1)


class KernelChatResponse(ContractModel):
    sessionId: str
    text: str
    promptTokens: int = Field(ge=0)
    completionTokens: int = Field(ge=0)


class KernelRecallRequest(ContractModel):
    sessionId: str = Field(min_length=1)
    prompt: str = Field(min_length=1)


class KernelRecallResponse(ContractModel):
    sessionId: str
    recalled: str
    persistent: str
    prompt: str


class KernelRememberRequest(ContractModel):
    sessionId: str = Field(min_length=1)
    userText: str = Field(min_length=1)
    assistantText: str = Field(min_length=1)


class HealthResponse(ContractModel):
    status: Literal["ok"]


class SseEventType(StrEnum):
    TASK_SNAPSHOT = "task.snapshot"
    TASK_STATUS = "task.status"
    TASK_PROGRESS = "task.progress"
    TASK_DELTA = "task.delta"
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


class SseTaskDeltaData(ContractModel):
    taskId: uuid.UUID
    channel: Literal["plan", "text"]
    delta: str = Field(min_length=1)


class SseTaskResultData(ContractModel):
    taskId: uuid.UUID
    operations: list[Operation]


class SseTaskErrorData(ContractModel):
    taskId: uuid.UUID
    error: ErrorResponse


class SseTaskSnapshotData(ContractModel):
    taskId: uuid.UUID
    status: TaskStatus
    percent: float | None = Field(default=None, ge=0, le=100)
    at: AwareDatetime | None = None
