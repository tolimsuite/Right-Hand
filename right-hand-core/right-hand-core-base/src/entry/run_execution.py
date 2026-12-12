"""Shared execution path for the synchronous and streamed run endpoints."""

from __future__ import annotations

import logging
import uuid
from collections.abc import Awaitable, Callable, Mapping
from contextlib import AbstractContextManager
from dataclasses import dataclass
from enum import StrEnum
from time import perf_counter
from typing import TYPE_CHECKING, Protocol

from pydantic import ValidationError

from checkpoint.approvals import APPROVAL_REQUIRED_CODE, ToolApprovalRequired, ToolApprovalStore
from config.settings import Settings
from contracts.agent_api import ErrorResponse, RunRequest, RunResponse, TaskCheckpoint, TaskStatus
from entry.trace_hooks import emit_run_trace
from graph.build import (
    GENERATION_PROMPT,
    GENERATION_PROMPT_VERSION,
    RunCancelled,
    run_task,
)
from moderation.gate import AgentRejected
from observability.tracing import TraceExporter
from write.generation_log import append as append_generation, log_path

if TYPE_CHECKING:
    from checkpoint.store import RunCheckpointStore
    from sessions.store import SessionStore
    from steering.queue import SessionRunQueue
    from tools.registry import ToolRegistry
    from write.persistence import MemoryStore

_logger = logging.getLogger(__name__)


class RunState(Protocol):
    response: RunResponse | None
    cancelled: bool
    running: bool
    lock: AbstractContextManager[bool]

    def is_cancelled(self) -> bool: ...


class RunAdmission(StrEnum):
    STARTED = "started"
    REPLAYED = "replayed"
    RUNNING = "running"


RunStateProvider = Callable[[uuid.UUID], RunState]
DeltaSink = Callable[[str], Awaitable[None]]
ToolProvider = Callable[[], "ToolRegistry"]


def begin_run(state: RunState) -> RunAdmission:
    with state.lock:
        if state.response is not None:
            return RunAdmission.REPLAYED
        if state.running:
            return RunAdmission.RUNNING
        state.running = True
        return RunAdmission.STARTED


def release_run(state: RunState) -> None:
    with state.lock:
        state.running = False


def replayed_response(state: RunState) -> RunResponse:
    response = state.response
    if response is None:
        raise RuntimeError("run state has no completed response")
    return response.model_copy(update={"replayed": True})


@dataclass(frozen=True, slots=True)
class RunDependencies:
    tools: ToolProvider | None = None
    sessions: SessionStore | None = None
    steering: SessionRunQueue | None = None
    checkpoints: RunCheckpointStore | None = None
    approvals: ToolApprovalStore | None = None
    memory: MemoryStore | None = None


async def execute_run(request: RunRequest, settings: Settings, state: RunState,
                      exporter: TraceExporter, on_delta: DeltaSink | None = None, *,
                      plan_sink: DeltaSink | None = None,
                      dependencies: RunDependencies | None = None) -> RunResponse:
    started = perf_counter()
    usage = {"prompt": 0, "completion": 0}
    resolved = RunDependencies() if dependencies is None else dependencies
    resumable: list[TaskCheckpoint] = []

    def usage_sink(prompt_tokens: int, completion_tokens: int) -> None:
        usage["prompt"] = prompt_tokens
        usage["completion"] = completion_tokens

    def checkpoint_sink(checkpoint: TaskCheckpoint) -> None:
        resumable.append(checkpoint)

    try:
        tools = resolved.tools() if resolved.tools is not None else None
        operations = await run_task(request, settings, is_cancelled=state.is_cancelled,
                                    on_delta=on_delta, usage_sink=usage_sink, on_plan=plan_sink,
                                    tools=tools, sessions=resolved.sessions,
                                    steering=resolved.steering, checkpoints=resolved.checkpoints,
                                    checkpoint_sink=checkpoint_sink, approvals=resolved.approvals,
                                    memory=resolved.memory)
    except RunCancelled:
        response = _cancelled(request.taskId)
    except ToolApprovalRequired as approval:
        _logger.info("run awaiting tool approval taskId=%s tool=%s", request.taskId, approval.tool)
        response = _failed(request, APPROVAL_REQUIRED_CODE, str(approval))
    except AgentRejected as rejected:
        _logger.info("run rejected taskId=%s code=%s", request.taskId, rejected.code)
        response = _failed(request, rejected.code, rejected.message)
    except ValidationError:
        # A ValidationError renders its input values; log the failure code without the traceback.
        _logger.warning("run rejected taskId=%s code=AGENT_INVALID_INPUT", request.taskId)
        response = _failed(request, "AGENT_INVALID_INPUT", "agent input invalid")
    except Exception:
        _logger.exception("run failed taskId=%s", request.taskId)
        response = _failed(request, "AGENT_FAILED", "agent run failed")
    else:
        response = RunResponse(
            taskId=request.taskId,
            status=TaskStatus.SUCCEEDED,
            operations=operations,
            checkpoint=request.checkpoint,
        )
        _record_generation(settings, request, usage, (perf_counter() - started) * 1000.0)
    response = _with_checkpoint(response, request, resumable)
    with state.lock:
        if state.cancelled:
            response = _cancelled(request.taskId)
        # An approval-blocked run holds no receipt: after the human decision the same task must run again.
        state.response = None if _awaiting_approval(response) else response
    _log_usage(request, usage)
    emit_run_trace(exporter, settings, request.taskId, response.status.value,
                   usage["prompt"], usage["completion"], (perf_counter() - started) * 1000)
    return response


def _awaiting_approval(response: RunResponse) -> bool:
    return (
        response.status == TaskStatus.FAILED
        and response.error is not None
        and response.error.code == APPROVAL_REQUIRED_CODE
    )


def _with_checkpoint(
    response: RunResponse, request: RunRequest, resumable: list[TaskCheckpoint]
) -> RunResponse:
    if response.status not in (TaskStatus.SUCCEEDED, TaskStatus.FAILED):
        return response
    return response.model_copy(
        update={"checkpoint": resumable[0] if resumable else request.checkpoint}
    )


def _log_usage(request: RunRequest, usage: Mapping[str, int]) -> None:
    # RunResponse has no usage field yet; billing reconciles these lines until the contract adds one.
    _logger.info(
        "run usage taskId=%s promptTokens=%d completionTokens=%d",
        request.taskId,
        usage["prompt"],
        usage["completion"],
    )


def _record_generation(
    settings: Settings, request: RunRequest, usage: Mapping[str, int], latency_ms: float
) -> None:
    # The audit row stays metadata only: prompt text never reaches the generation log.
    entry = {
        "session_id": str(request.taskId),
        "prompt_name": GENERATION_PROMPT,
        "prompt_version": GENERATION_PROMPT_VERSION,
        "model": settings.inference_model,
        "status": TaskStatus.SUCCEEDED.value,
        "prompt_tokens": usage["prompt"],
        "completion_tokens": usage["completion"],
        "latency_ms": round(latency_ms, 3),
    }
    try:
        append_generation(log_path(settings.memory_dir), entry)
    except OSError:
        _logger.warning("generation log write skipped taskId=%s", request.taskId, exc_info=True)


def _failed(request: RunRequest, code: str, message: str) -> RunResponse:
    return RunResponse(
        taskId=request.taskId,
        status=TaskStatus.FAILED,
        operations=[],
        error=ErrorResponse(code=code, message=message),
        checkpoint=request.checkpoint,
    )


def _cancelled(task_id: uuid.UUID) -> RunResponse:
    return RunResponse(taskId=task_id, status=TaskStatus.CANCELLED, operations=[], replayed=False)
