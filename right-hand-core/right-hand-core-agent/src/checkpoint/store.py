"""File-backed run progress that lets a failed run resume without repeating finished steps."""

from __future__ import annotations

import json
import os
import tempfile
import uuid
from collections.abc import Callable, Mapping, Sequence
from dataclasses import dataclass, replace
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

from contracts.agent_api import TaskCheckpoint


@dataclass(frozen=True, slots=True)
class ToolStep:
    name: str
    arguments: str
    payload: dict[str, Any]
    failed: bool

    def __post_init__(self) -> None:
        if not isinstance(self.name, str) or not self.name.strip():
            raise ValueError("checkpoint_invalid_step: name")
        if not isinstance(self.arguments, str):
            raise ValueError(f"checkpoint_invalid_step: arguments {self.name}")
        if not isinstance(self.payload, Mapping):
            raise ValueError(f"checkpoint_invalid_step: payload {self.name}")
        object.__setattr__(self, "payload", dict(self.payload))


@dataclass(frozen=True, slots=True)
class RunProgress:
    task_id: str
    resume_token: str
    updated_at: datetime
    plan: str = ""
    steps: tuple[ToolStep, ...] = ()
    operations: tuple[dict[str, Any], ...] = ()


class RunCheckpointStore:
    def __init__(
        self, directory: str | Path, *, clock: Callable[[], datetime] | None = None
    ) -> None:
        self._directory = Path(directory)
        self._clock = clock or _utc_now

    def resume(self, task_id: str, resume_token: str) -> RunProgress | None:
        if not isinstance(resume_token, str) or not resume_token:
            raise ValueError("checkpoint_resume_token_required")
        progress = self.load(task_id)
        if progress is None or progress.resume_token != resume_token:
            return None
        return progress

    def load(self, task_id: str) -> RunProgress | None:
        key = _task_key(task_id)
        path = self._directory / f"{key}.json"
        try:
            text = path.read_text("utf-8")
        except FileNotFoundError:
            return None
        return _progress_of(key, _document_of(key, text))

    def start(self, task_id: str) -> RunProgress:
        return RunProgress(
            task_id=_task_key(task_id),
            resume_token=uuid.uuid4().hex,
            updated_at=self._now(),
        )

    def save(self, progress: RunProgress) -> RunProgress:
        stamped = replace(progress, updated_at=self._now())
        path = self._directory / f"{stamped.task_id}.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        descriptor, temporary = tempfile.mkstemp(
            prefix=f".{path.name}.", suffix=".tmp", dir=path.parent
        )
        try:
            with os.fdopen(descriptor, "w", encoding="utf-8") as stream:
                json.dump(_document(stamped), stream, ensure_ascii=False, separators=(",", ":"))
            os.replace(temporary, path)
        finally:
            Path(temporary).unlink(missing_ok=True)
        return stamped

    def _now(self) -> datetime:
        stamp = self._clock()
        if stamp.tzinfo is None:
            raise ValueError(f"checkpoint_requires_timezone_aware_clock: {stamp!r}")
        return stamp


class RunProgressDraft:
    """Mutable per-run accumulator that persists progress after every completed tool step."""

    def __init__(
        self, store: RunCheckpointStore, task_id: str, resume: RunProgress | None
    ) -> None:
        self._store = store
        self._task_id = task_id
        self._progress = resume

    @property
    def resume(self) -> RunProgress | None:
        return self._progress

    def begin(self) -> None:
        self._progress = self._store.save(self._store.start(self._task_id))

    def add_plan(self, plan: str) -> None:
        self._update(plan=plan)

    def add_step(self, step: ToolStep) -> None:
        self._update(steps=(*self._current().steps, step))

    def truncate_steps(self, keep: int) -> None:
        current = self._current()
        if keep < len(current.steps):
            self._update(steps=current.steps[:keep])

    def record_operations(self, operations: Sequence[Mapping[str, Any]]) -> None:
        self._update(operations=tuple(dict(operation) for operation in operations))

    def checkpoint(self) -> TaskCheckpoint | None:
        if self._progress is None:
            return None
        return checkpoint_of(self._progress)

    def _current(self) -> RunProgress:
        if self._progress is None:
            self.begin()
        return self._progress

    def _update(self, **changes: Any) -> None:
        self._progress = self._store.save(replace(self._current(), **changes))


def checkpoint_of(progress: RunProgress) -> TaskCheckpoint:
    return TaskCheckpoint(
        providerTaskIds=[],
        artifacts=[],
        resumeToken=progress.resume_token,
        updatedAt=progress.updated_at,
    )


def _task_key(task_id: str) -> str:
    try:
        return str(uuid.UUID(task_id))
    except (AttributeError, TypeError, ValueError) as error:
        raise ValueError(f"checkpoint_invalid_task_id: {task_id!r}") from error


def _document(progress: RunProgress) -> dict[str, Any]:
    return {
        "taskId": progress.task_id,
        "resumeToken": progress.resume_token,
        "plan": progress.plan,
        "steps": [
            {
                "name": step.name,
                "arguments": step.arguments,
                "payload": step.payload,
                "failed": step.failed,
            }
            for step in progress.steps
        ],
        "operations": [dict(operation) for operation in progress.operations],
        "updatedAt": progress.updated_at.isoformat(),
    }


def _document_of(task_id: str, text: str) -> Mapping[str, Any]:
    try:
        document = json.loads(text)
    except json.JSONDecodeError as error:
        raise RuntimeError(f"checkpoint_corrupt: {task_id}") from error
    if not isinstance(document, Mapping):
        raise RuntimeError(f"checkpoint_corrupt: {task_id}")
    return document


def _progress_of(task_id: str, document: Mapping[str, Any]) -> RunProgress:
    resume_token = document.get("resumeToken")
    plan = document.get("plan", "")
    steps = document.get("steps", [])
    operations = document.get("operations", [])
    updated_at = document.get("updatedAt")
    if (
        not isinstance(resume_token, str)
        or not resume_token
        or not isinstance(plan, str)
        or not isinstance(steps, list)
        or not isinstance(operations, list)
        or not isinstance(updated_at, str)
    ):
        raise RuntimeError(f"checkpoint_corrupt: {task_id}")
    try:
        stamp = datetime.fromisoformat(updated_at)
    except ValueError as error:
        raise RuntimeError(f"checkpoint_corrupt: {task_id}") from error
    if stamp.tzinfo is None:
        raise RuntimeError(f"checkpoint_corrupt: {task_id}")
    return RunProgress(
        task_id=task_id,
        resume_token=resume_token,
        updated_at=stamp,
        plan=plan,
        steps=tuple(_step_of(task_id, item) for item in steps),
        operations=tuple(_operation_of(task_id, item) for item in operations),
    )


def _step_of(task_id: str, item: Any) -> ToolStep:
    if not isinstance(item, Mapping):
        raise RuntimeError(f"checkpoint_corrupt: {task_id}")
    name = item.get("name")
    arguments = item.get("arguments")
    payload = item.get("payload")
    failed = item.get("failed")
    if (
        not isinstance(name, str)
        or not name
        or not isinstance(arguments, str)
        or not isinstance(payload, Mapping)
        or not isinstance(failed, bool)
    ):
        raise RuntimeError(f"checkpoint_corrupt: {task_id}")
    return ToolStep(name=name, arguments=arguments, payload=dict(payload), failed=failed)


def _operation_of(task_id: str, item: Any) -> dict[str, Any]:
    if not isinstance(item, Mapping):
        raise RuntimeError(f"checkpoint_corrupt: {task_id}")
    return dict(item)


def _utc_now() -> datetime:
    return datetime.now(UTC)
