"""Opt-in Langfuse-compatible ingestion exporter for minimal run generation events."""

from __future__ import annotations

import base64
import logging
import uuid
from dataclasses import dataclass
from datetime import UTC, datetime, timedelta
from typing import Any

import httpx

from config.settings import Settings

_logger = logging.getLogger(__name__)

INGESTION_PATH = "/api/public/ingestion"
REQUEST_TIMEOUT_SECONDS = 5.0
TRACE_NAME = "agent.run"
GENERATION_NAME = "agent.generate"
STATUS_SUCCEEDED = "SUCCEEDED"
STATUS_FAILED = "FAILED"
STATUS_CANCELLED = "CANCELLED"
TRACE_STATUSES = (STATUS_SUCCEEDED, STATUS_FAILED, STATUS_CANCELLED)
_LEVEL_BY_STATUS = {
    STATUS_SUCCEEDED: "DEFAULT",
    STATUS_CANCELLED: "WARNING",
    STATUS_FAILED: "ERROR",
}


@dataclass(frozen=True, slots=True)
class GenerationTrace:
    trace_id: str
    model: str
    prompt_tokens: int
    completion_tokens: int
    latency_ms: float
    status: str

    def __post_init__(self) -> None:
        if not self.trace_id.strip():
            raise ValueError("trace_id must not be blank")
        if not self.model.strip():
            raise ValueError("model must not be blank")
        if self.prompt_tokens < 0 or self.completion_tokens < 0:
            raise ValueError("token counts must not be negative")
        if self.latency_ms < 0:
            raise ValueError("latency_ms must not be negative")
        if self.status not in TRACE_STATUSES:
            raise ValueError(f"unsupported trace status {self.status!r}")


class TraceExporter:
    def __init__(
        self,
        *,
        host: str | None,
        public_key: str | None,
        secret_key: str | None,
        timeout_seconds: float = REQUEST_TIMEOUT_SECONDS,
    ) -> None:
        provided = [value for value in (host, public_key, secret_key) if value]
        if provided and len(provided) < 3:
            raise ValueError("langfuse_tracing_incomplete: host and both API keys are required together")
        self._endpoint = f"{host.rstrip('/')}{INGESTION_PATH}" if host else None
        self._authorization = _basic_auth(public_key, secret_key) if public_key and secret_key else None
        self._timeout_seconds = timeout_seconds
        self._failure_logged = False

    @classmethod
    def from_settings(cls, settings: Settings) -> TraceExporter:
        return cls(
            host=settings.langfuse_host,
            public_key=settings.langfuse_public_key,
            secret_key=settings.langfuse_secret_key,
        )

    @property
    def configured(self) -> bool:
        return self._endpoint is not None

    async def record(self, trace: GenerationTrace) -> None:
        if self._endpoint is None:
            return
        try:
            async with httpx.AsyncClient(timeout=self._timeout_seconds) as client:
                response = await client.post(
                    self._endpoint,
                    headers={"Authorization": self._authorization, "Content-Type": "application/json"},
                    json=_payload(trace),
                )
                response.raise_for_status()
        except (httpx.HTTPError, httpx.InvalidURL) as error:
            self._log_failure(trace, error)

    def _log_failure(self, trace: GenerationTrace, error: Exception) -> None:
        if self._failure_logged:
            return
        self._failure_logged = True
        _logger.warning("langfuse export failed traceId=%s error=%s", trace.trace_id, type(error).__name__)


def _basic_auth(public_key: str, secret_key: str) -> str:
    encoded = base64.b64encode(f"{public_key}:{secret_key}".encode()).decode("ascii")
    return f"Basic {encoded}"


def _payload(trace: GenerationTrace) -> dict[str, Any]:
    ended_at = datetime.now(UTC)
    started_at = ended_at - timedelta(milliseconds=trace.latency_ms)
    return {
        "batch": [
            {
                "id": str(uuid.uuid4()),
                "type": "trace-create",
                "timestamp": ended_at.isoformat(),
                "body": {
                    "id": trace.trace_id,
                    "name": TRACE_NAME,
                    "metadata": {"status": trace.status},
                },
            },
            {
                "id": str(uuid.uuid4()),
                "type": "generation-create",
                "timestamp": ended_at.isoformat(),
                "body": {
                    "id": str(uuid.uuid4()),
                    "traceId": trace.trace_id,
                    "name": GENERATION_NAME,
                    "model": trace.model,
                    "startTime": started_at.isoformat(),
                    "endTime": ended_at.isoformat(),
                    "level": _LEVEL_BY_STATUS[trace.status],
                    "usageDetails": {
                        "input": trace.prompt_tokens,
                        "output": trace.completion_tokens,
                        "total": trace.prompt_tokens + trace.completion_tokens,
                    },
                },
            },
        ]
    }
