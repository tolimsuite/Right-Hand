"""SSE transport for streamed agent runs (contract v1.3)."""

from __future__ import annotations

import asyncio
import itertools
from collections.abc import AsyncIterator, Awaitable, Callable

from fastapi import APIRouter, Response
from fastapi.responses import JSONResponse, StreamingResponse

from config.api import API_PREFIX
from config.settings import Settings
from contracts.agent_api import ErrorResponse, RunDeltaEvent, RunRequest, RunResponse
from entry.run_execution import (
    RunAdmission,
    RunDependencies,
    RunState,
    RunStateProvider,
    begin_run,
    execute_run,
    release_run,
    replayed_response,
)
from observability.tracing import TraceExporter

SSE_MEDIA_TYPE = "text/event-stream"
_COALESCE_CHARS = 64
_run_tasks: set[asyncio.Task[None]] = set()


class DeltaCoalescer:
    def __init__(self, flush_chars: int = _COALESCE_CHARS) -> None:
        self._flush_chars = flush_chars
        self._buffer = ""

    def push(self, delta: str) -> str | None:
        self._buffer += delta
        if len(self._buffer) >= self._flush_chars:
            return self.flush()
        return None

    def flush(self) -> str | None:
        if not self._buffer:
            return None
        chunk = self._buffer
        self._buffer = ""
        return chunk


def create_run_stream_router(settings: Settings, state_provider: RunStateProvider,
                             exporter: TraceExporter,
                             dependencies: RunDependencies | None = None) -> APIRouter:
    router = APIRouter(tags=["runs"])

    @router.post(
        API_PREFIX + "/runs/stream",
        responses={409: {"model": ErrorResponse, "description": "run already in progress"}},
    )
    async def stream_run(request: RunRequest) -> Response:
        state = state_provider(request.taskId)
        admission = begin_run(state)
        if admission == RunAdmission.REPLAYED:
            return StreamingResponse(_completed_only(replayed_response(state)), media_type=SSE_MEDIA_TYPE)
        if admission == RunAdmission.RUNNING:
            return JSONResponse(
                status_code=409,
                content={"code": "RUN_IN_PROGRESS", "message": "run already in progress"},
            )
        return StreamingResponse(_run_events(request, state, settings, exporter, dependencies),
                                 media_type=SSE_MEDIA_TYPE)

    return router


class ChannelDeltaPump:
    def __init__(self, emit: Callable[[str, str], Awaitable[None]]) -> None:
        self._emit = emit
        self._text = DeltaCoalescer()

    async def push(self, channel: str, delta: str) -> None:
        if channel == "plan":
            # Plan progress lines are discrete events; coalescing would delay them until the end.
            await self._emit(channel, delta)
            return
        chunk = self._text.push(delta)
        if chunk is not None:
            await self._emit(channel, chunk)

    async def flush(self) -> None:
        chunk = self._text.flush()
        if chunk is not None:
            await self._emit("text", chunk)


async def _completed_only(response: RunResponse) -> AsyncIterator[str]:
    yield _format_event("run.completed", response)


async def _run_events(request: RunRequest, state: RunState, settings: Settings,
                      exporter: TraceExporter,
                      dependencies: RunDependencies | None) -> AsyncIterator[str]:
    queue: asyncio.Queue[tuple[str, RunDeltaEvent | RunResponse] | None] = asyncio.Queue()
    sequence = itertools.count(1)

    async def emit_delta(channel: str, delta: str) -> None:
        await queue.put(("run.delta", RunDeltaEvent(
            taskId=request.taskId, seq=next(sequence), channel=channel, delta=delta)))

    pump = ChannelDeltaPump(emit_delta)

    async def on_delta(delta: str) -> None:
        await pump.push("text", delta)

    async def on_plan(delta: str) -> None:
        await pump.push("plan", delta)

    async def execute() -> None:
        try:
            response = await execute_run(request, settings, state, exporter, on_delta,
                                         plan_sink=on_plan, dependencies=dependencies)
            await pump.flush()
            await queue.put(("run.completed", response))
        finally:
            release_run(state)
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


def _format_event(event: str, payload: RunDeltaEvent | RunResponse) -> str:
    return f"event: {event}\ndata: {payload.model_dump_json()}\n\n"
