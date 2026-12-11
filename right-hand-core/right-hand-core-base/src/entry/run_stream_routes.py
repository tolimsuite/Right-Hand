"""SSE transport for streamed agent runs (contract v1.3)."""

from __future__ import annotations

import asyncio
import itertools
import logging
import uuid
from collections.abc import AsyncIterator, Awaitable, Callable
from contextlib import AbstractContextManager
from time import perf_counter
from typing import Protocol

from fastapi import APIRouter
from fastapi.responses import StreamingResponse
from pydantic import ValidationError

from config.settings import Settings
from contracts.agent_api import ErrorResponse, RunDeltaEvent, RunRequest, RunResponse, TaskStatus
from entry.trace_hooks import emit_run_trace
from graph.build import RunCancelled, run_task
from moderation.gate import AgentRejected
from observability.tracing import TraceExporter

_logger = logging.getLogger(__name__)

SSE_MEDIA_TYPE = "text/event-stream"
_DELTA_CHANNEL = "text"
_run_tasks: set[asyncio.Task[None]] = set()


class RunState(Protocol):
    response: RunResponse | None
    cancelled: bool
    lock: AbstractContextManager[bool]

    def is_cancelled(self) -> bool: ...


RunStateProvider = Callable[[uuid.UUID], RunState]


def create_run_stream_router(settings: Settings, state_provider: RunStateProvider,
                             exporter: TraceExporter) -> APIRouter:
    router = APIRouter(tags=["runs"])

    @router.post("/v1/runs/stream")
    async def stream_run(request: RunRequest) -> StreamingResponse:
        state = state_provider(request.taskId)
        with state.lock:
            completed = state.response
        if completed is not None:
            replay = completed.model_copy(update={"replayed": True})
            return StreamingResponse(_completed_only(replay), media_type=SSE_MEDIA_TYPE)
        return StreamingResponse(_run_events(request, state, settings, exporter),
                                 media_type=SSE_MEDIA_TYPE)

    return router


async def _completed_only(response: RunResponse) -> AsyncIterator[str]:
    yield _format_event("run.completed", response)


async def _run_events(request: RunRequest, state: RunState, settings: Settings,
                      exporter: TraceExporter) -> AsyncIterator[str]:
    queue: asyncio.Queue[tuple[str, RunDeltaEvent | RunResponse] | None] = asyncio.Queue()
    sequence = itertools.count(1)

    async def on_delta(delta: str) -> None:
        await queue.put(("run.delta", RunDeltaEvent(
            taskId=request.taskId, seq=next(sequence), channel=_DELTA_CHANNEL, delta=delta)))

    async def execute() -> None:
        response = await _execute_run(request, state, settings, exporter, on_delta)
        await queue.put(("run.completed", response))
        await queue.put(None)

    task = asyncio.create_task(execute())
    _run_tasks.add(task)
    task.add_done_callback(_run_tasks.discard)
    while True:
        item = await queue.get()
        if item is None:
            return
        event, payload = item
        yield _format_event(event, payload)


async def _execute_run(request: RunRequest, state: RunState, settings: Settings,
                       exporter: TraceExporter,
                       on_delta: Callable[[str], Awaitable[None]]) -> RunResponse:
    started = perf_counter()
    usage = {"prompt": 0, "completion": 0}

    def usage_sink(prompt_tokens: int, completion_tokens: int) -> None:
        usage["prompt"] = prompt_tokens
        usage["completion"] = completion_tokens

    try:
        operations = await run_task(request, settings, is_cancelled=state.is_cancelled,
                                    on_delta=on_delta, usage_sink=usage_sink)
    except RunCancelled:
        response = _cancelled(request.taskId)
    except AgentRejected as rejected:
        _logger.info("run rejected taskId=%s code=%s", request.taskId, rejected.code)
        response = RunResponse(
            taskId=request.taskId,
            status=TaskStatus.FAILED,
            operations=[],
            error=ErrorResponse(code=rejected.code, message=rejected.message),
            checkpoint=request.checkpoint,
        )
    except ValidationError:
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
    emit_run_trace(exporter, settings, request.taskId, response.status.value,
                   usage["prompt"], usage["completion"], (perf_counter() - started) * 1000)
    return response


def _cancelled(task_id: uuid.UUID) -> RunResponse:
    return RunResponse(taskId=task_id, status=TaskStatus.CANCELLED, operations=[], replayed=False)


def _format_event(event: str, payload: RunDeltaEvent | RunResponse) -> str:
    return f"event: {event}\ndata: {payload.model_dump_json()}\n\n"
