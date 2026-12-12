"""File-backed human approvals that gate configured tool calls before execution."""

from __future__ import annotations

import json
import os
import tempfile
import threading
import uuid
from collections.abc import Callable, Mapping
from dataclasses import dataclass, replace
from datetime import UTC, datetime
from enum import StrEnum
from pathlib import Path
from typing import Any

from checkpoint.store import task_key

APPROVAL_REQUIRED_CODE = "AGENT_TOOL_APPROVAL_REQUIRED"


class ApprovalStatus(StrEnum):
    PENDING = "PENDING"
    APPROVED = "APPROVED"
    REJECTED = "REJECTED"


class ToolApprovalNotFound(LookupError):
    pass


class ToolApprovalDecided(RuntimeError):
    pass


class ToolApprovalRequired(RuntimeError):
    def __init__(self, task_id: str, token: str, tool: str) -> None:
        super().__init__(f"tool_approval_required: {tool} {token}")
        self.task_id = task_id
        self.token = token
        self.tool = tool


@dataclass(frozen=True, slots=True)
class ToolApproval:
    task_id: str
    token: str
    tool: str
    arguments_digest: str
    status: ApprovalStatus
    created_at: datetime
    decided_at: datetime | None = None

    def __post_init__(self) -> None:
        if not isinstance(self.token, str) or not self.token:
            raise ValueError("tool_approval_invalid: token")
        if not isinstance(self.tool, str) or not self.tool.strip():
            raise ValueError("tool_approval_invalid: tool")
        if not isinstance(self.arguments_digest, str) or not self.arguments_digest:
            raise ValueError("tool_approval_invalid: arguments_digest")
        if not isinstance(self.status, ApprovalStatus):
            raise ValueError(f"tool_approval_invalid: status {self.status!r}")


class ToolApprovalStore:
    def __init__(
        self, directory: str | Path, *, clock: Callable[[], datetime] | None = None
    ) -> None:
        self._directory = Path(directory)
        self._clock = clock or _utc_now
        self._lock = threading.Lock()

    def request(self, task_id: str, tool: str, arguments_digest: str) -> ToolApproval:
        key = task_key(task_id)
        if not isinstance(tool, str) or not tool.strip():
            raise ValueError("tool_approval_invalid: tool")
        if not isinstance(arguments_digest, str) or not arguments_digest:
            raise ValueError("tool_approval_invalid: arguments_digest")
        with self._lock:
            approvals = self._read(key)
            for approval in approvals:
                if approval.tool == tool and approval.arguments_digest == arguments_digest:
                    return approval
            created = ToolApproval(
                task_id=key,
                token=uuid.uuid4().hex,
                tool=tool,
                arguments_digest=arguments_digest,
                status=ApprovalStatus.PENDING,
                created_at=self._now(),
            )
            self._write(key, [*approvals, created])
            return created

    def get(self, task_id: str, token: str) -> ToolApproval:
        for approval in self._read(task_key(task_id)):
            if approval.token == token:
                return approval
        raise ToolApprovalNotFound(f"tool_approval_not_found: {token}")

    def pending(self, task_id: str) -> tuple[ToolApproval, ...]:
        return tuple(
            approval
            for approval in self._read(task_key(task_id))
            if approval.status is ApprovalStatus.PENDING
        )

    def decide(self, task_id: str, token: str, *, approved: bool) -> ToolApproval:
        key = task_key(task_id)
        target = ApprovalStatus.APPROVED if approved else ApprovalStatus.REJECTED
        with self._lock:
            approvals = self._read(key)
            for index, approval in enumerate(approvals):
                if approval.token != token:
                    continue
                if approval.status is target:
                    return approval
                if approval.status is not ApprovalStatus.PENDING:
                    raise ToolApprovalDecided(f"tool_approval_decided: {token} {approval.status.value}")
                decided = replace(approval, status=target, decided_at=self._now())
                self._write(key, [*approvals[:index], decided, *approvals[index + 1 :]])
                return decided
            raise ToolApprovalNotFound(f"tool_approval_not_found: {token}")

    def _read(self, key: str) -> list[ToolApproval]:
        path = self._directory / f"{key}.json"
        try:
            text = path.read_text("utf-8")
        except FileNotFoundError:
            return []
        return _approvals_of(key, _document_of(key, text))

    def _write(self, key: str, approvals: list[ToolApproval]) -> None:
        path = self._directory / f"{key}.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        descriptor, temporary = tempfile.mkstemp(
            prefix=f".{path.name}.", suffix=".tmp", dir=path.parent
        )
        try:
            with os.fdopen(descriptor, "w", encoding="utf-8") as stream:
                json.dump(_document(key, approvals), stream, ensure_ascii=False, separators=(",", ":"))
            os.replace(temporary, path)
        finally:
            Path(temporary).unlink(missing_ok=True)

    def _now(self) -> datetime:
        stamp = self._clock()
        if stamp.tzinfo is None:
            raise ValueError(f"tool_approval_requires_timezone_aware_clock: {stamp!r}")
        return stamp


def _document(key: str, approvals: list[ToolApproval]) -> dict[str, Any]:
    return {
        "taskId": key,
        "approvals": [
            {
                "token": approval.token,
                "tool": approval.tool,
                "argumentsDigest": approval.arguments_digest,
                "status": approval.status.value,
                "createdAt": approval.created_at.isoformat(),
                "decidedAt": None if approval.decided_at is None else approval.decided_at.isoformat(),
            }
            for approval in approvals
        ],
    }


def _document_of(key: str, text: str) -> Mapping[str, Any]:
    try:
        document = json.loads(text)
    except json.JSONDecodeError as error:
        raise RuntimeError(f"tool_approval_corrupt: {key}") from error
    if not isinstance(document, Mapping):
        raise RuntimeError(f"tool_approval_corrupt: {key}")
    return document


def _approvals_of(key: str, document: Mapping[str, Any]) -> list[ToolApproval]:
    raw = document.get("approvals")
    if not isinstance(raw, list):
        raise RuntimeError(f"tool_approval_corrupt: {key}")
    return [_approval_of(key, item) for item in raw]


def _approval_of(key: str, item: Any) -> ToolApproval:
    if not isinstance(item, Mapping):
        raise RuntimeError(f"tool_approval_corrupt: {key}")
    token = item.get("token")
    tool = item.get("tool")
    digest = item.get("argumentsDigest")
    status = item.get("status")
    created_at = item.get("createdAt")
    decided_at = item.get("decidedAt")
    if (
        not isinstance(token, str)
        or not token
        or not isinstance(tool, str)
        or not tool
        or not isinstance(digest, str)
        or not digest
        or not isinstance(status, str)
        or not isinstance(created_at, str)
        or (decided_at is not None and not isinstance(decided_at, str))
    ):
        raise RuntimeError(f"tool_approval_corrupt: {key}")
    try:
        parsed_status = ApprovalStatus(status)
        parsed_created = datetime.fromisoformat(created_at)
        parsed_decided = None if decided_at is None else datetime.fromisoformat(decided_at)
    except ValueError as error:
        raise RuntimeError(f"tool_approval_corrupt: {key}") from error
    if parsed_created.tzinfo is None or (parsed_decided is not None and parsed_decided.tzinfo is None):
        raise RuntimeError(f"tool_approval_corrupt: {key}")
    return ToolApproval(
        task_id=key,
        token=token,
        tool=tool,
        arguments_digest=digest,
        status=parsed_status,
        created_at=parsed_created,
        decided_at=parsed_decided,
    )


def _utc_now() -> datetime:
    return datetime.now(UTC)
