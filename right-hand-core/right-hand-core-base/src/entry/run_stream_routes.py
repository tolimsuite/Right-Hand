"""SSE transport for streamed agent runs (contract v1.3)."""

from __future__ import annotations

import asyncio
import itertools
from collections.abc import AsyncIterator

from fastapi import APIRouter
from fastapi.responses import StreamingResponse

from config.api import API_PREFIX
from config.settings import Settings
from contracts.agent_api import RunDeltaEvent, RunRequest, RunResponse
from entry.run_execution import RunState, RunStateProvider, execute_run
from observability.tracing import TraceExporter

SSE_MEDIA_TYPE = "text/event-stream"
_DELTA_CHANNEL = "text"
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
                             exporter: TraceExporter) -> APIRouter:
    router = APIRouter(tags=["runs"])

    @router.post(API_PREFIX + "/runs/stream")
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
    coalescer = DeltaCoalescer()

    async def emit_delta(delta: str) -> None:
        await queue.put(("run.delta", RunDeltaEvent(
            taskId=request.taskId, seq=next(sequence), channel=_DELTA_CHANNEL, delta=delta)))

    async def on_delta(delta: str) -> None:
        chunk = coalescer.push(delta)
        if chunk is not None:
            await emit_delta(chunk)

    async def execute() -> None:
        response = await execute_run(request, settings, state, exporter, on_delta)
        remainder = coalescer.flush()
        if remainder is not None:
            await emit_delta(remainder)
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


def _format_event(event: str, payload: RunDeltaEvent | RunResponse) -> str:
    return f"event: {event}\ndata: {payload.model_dump_json()}\n\n"
