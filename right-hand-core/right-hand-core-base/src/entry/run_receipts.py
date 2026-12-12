"""Durable run receipts keeping replay and cancel available across a process restart."""

from __future__ import annotations

import json
import logging
import os
import threading
from collections.abc import Callable
from datetime import UTC, datetime, timedelta
from pathlib import Path
from typing import Any

from contracts.agent_api import RunResponse

DEFAULT_MAX_ENTRIES = 500
DEFAULT_TTL_SECONDS = 86400.0
RECEIPT_FILE = "run-receipts.jsonl"

_logger = logging.getLogger(__name__)


class RunReceiptStore:
    def __init__(
        self,
        directory: Path | str,
        *,
        max_entries: int = DEFAULT_MAX_ENTRIES,
        ttl_seconds: float = DEFAULT_TTL_SECONDS,
        clock: Callable[[], datetime] | None = None,
    ) -> None:
        if isinstance(max_entries, bool) or not isinstance(max_entries, int) or max_entries < 1:
            raise ValueError(f"run_receipt_max_entries must be at least 1: {max_entries!r}")
        if isinstance(ttl_seconds, bool) or not isinstance(ttl_seconds, (int, float)) or ttl_seconds <= 0:
            raise ValueError(f"run_receipt_ttl_seconds must be positive: {ttl_seconds!r}")
        self._path = Path(directory) / RECEIPT_FILE
        self._max_entries = max_entries
        self._ttl = timedelta(seconds=float(ttl_seconds))
        self._clock = clock or _utc_now
        self._lock = threading.Lock()
        self._receipts: dict[str, tuple[RunResponse, datetime]] = {}
        self._lines = 0
        self._load()

    def get(self, task_id: str) -> RunResponse | None:
        with self._lock:
            entry = self._receipts.get(task_id)
        return None if entry is None else entry[0]

    def record(self, response: RunResponse) -> None:
        stamp = self._clock()
        line = json.dumps(
            {
                "taskId": str(response.taskId),
                "recordedAt": stamp.isoformat(),
                "response": response.model_dump(mode="json"),
            },
            ensure_ascii=False,
        )
        with self._lock:
            self._receipts[str(response.taskId)] = (response, stamp)
            self._append(line)
            if self._prune_locked(stamp) > 0:
                self._rewrite_locked()

    def prune(self) -> int:
        with self._lock:
            dropped = self._prune_locked(self._clock())
            if dropped > 0:
                self._rewrite_locked()
            return dropped

    def _prune_locked(self, now: datetime) -> int:
        cutoff = now - self._ttl
        expired = [key for key, (_response, recorded_at) in self._receipts.items() if recorded_at < cutoff]
        for key in expired:
            del self._receipts[key]
        dropped = len(expired)
        ordered = sorted(self._receipts, key=lambda key: self._receipts[key][1])
        overflow = len(ordered) - self._max_entries
        if overflow > 0:
            for key in ordered[:overflow]:
                del self._receipts[key]
            dropped += overflow
        return dropped

    def _append(self, line: str) -> None:
        self._path.parent.mkdir(parents=True, exist_ok=True)
        with self._path.open("a", encoding="utf-8") as handle:
            handle.write(line)
            handle.write("\n")
        self._lines += 1
        if self._lines > 2 * self._max_entries:
            self._rewrite_locked()

    def _rewrite_locked(self) -> None:
        ordered = sorted(self._receipts.items(), key=lambda item: item[1][1])
        document = "".join(
            json.dumps(
                {
                    "taskId": key,
                    "recordedAt": recorded_at.isoformat(),
                    "response": response.model_dump(mode="json"),
                },
                ensure_ascii=False,
            )
            + "\n"
            for key, (response, recorded_at) in ordered
        )
        self._path.parent.mkdir(parents=True, exist_ok=True)
        temporary = self._path.with_name(f"{self._path.name}.tmp")
        temporary.write_text(document, encoding="utf-8")
        os.replace(temporary, self._path)
        self._lines = len(ordered)

    def _load(self) -> None:
        if not self._path.exists():
            return
        content = self._path.read_text(encoding="utf-8")
        lines = content.splitlines()
        for index, line in enumerate(lines):
            if not line.strip():
                continue
            try:
                document = json.loads(line)
            except json.JSONDecodeError as error:
                # A crash can leave one truncated trailing line; every earlier line stays valid.
                if index == len(lines) - 1 and not content.endswith("\n"):
                    _logger.warning("run receipt file ends with a partial line path=%s", self._path)
                    break
                raise ValueError(f"run_receipt_store_corrupt: {self._path}") from error
            response, recorded_at = _receipt_from(document, self._path)
            self._receipts[str(response.taskId)] = (response, recorded_at)
            self._lines += 1
        if self._prune_locked(self._clock()) > 0:
            self._rewrite_locked()


def _receipt_from(document: Any, path: Path) -> tuple[RunResponse, datetime]:
    if not isinstance(document, dict):
        raise ValueError(f"run_receipt_store_corrupt: {path}")
    task_id = document.get("taskId")
    recorded_at = document.get("recordedAt")
    payload = document.get("response")
    if not isinstance(task_id, str) or not isinstance(recorded_at, str) or not isinstance(payload, dict):
        raise ValueError(f"run_receipt_store_corrupt: {path}")
    try:
        stamp = datetime.fromisoformat(recorded_at)
    except ValueError as error:
        raise ValueError(f"run_receipt_store_corrupt: {path}") from error
    if stamp.tzinfo is None:
        raise ValueError(f"run_receipt_store_corrupt: {path}")
    response = RunResponse.model_validate(payload)
    if str(response.taskId) != task_id:
        raise ValueError(f"run_receipt_store_corrupt: {path}")
    return response, stamp


def _utc_now() -> datetime:
    return datetime.now(UTC)
