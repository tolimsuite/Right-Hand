"""Run-level tracing hook: emit optional Langfuse generation traces without blocking runs."""

from __future__ import annotations

import asyncio
import uuid

from config.settings import Settings
from observability.tracing import GenerationTrace, TraceExporter

_pending: set[asyncio.Task[None]] = set()


def emit_run_trace(exporter: TraceExporter, settings: Settings, task_id: uuid.UUID, status: str,
                   prompt_tokens: int, completion_tokens: int, latency_ms: float) -> None:
    if not exporter.configured:
        return
    trace = GenerationTrace(
        trace_id=str(task_id),
        model=settings.inference_model,
        prompt_tokens=prompt_tokens,
        completion_tokens=completion_tokens,
        latency_ms=latency_ms,
        status=status,
    )
    task = asyncio.create_task(exporter.record(trace))
    _pending.add(task)
    task.add_done_callback(_pending.discard)
