"""Session registry and per-session message log kept in memory or in a JSON file."""

from __future__ import annotations

import json
import os
import uuid
from collections.abc import Callable
from dataclasses import dataclass, replace
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

MESSAGE_ROLES = frozenset({"system", "user", "assistant", "tool", "subagent"})
STORE_FILE = "sessions.json"


@dataclass(frozen=True, slots=True)
class SessionMessage:
    seq: int
    role: str
    content: str
    at: datetime


@dataclass(frozen=True, slots=True)
class AgentSession:
    id: str
    title: str
    created_at: datetime
    updated_at: datetime
    parent_id: str | None = None
    branch_from_message: int | None = None


class SessionStore:
    def __init__(
        self,
        directory: Path | str | None = None,
        *,
        clock: Callable[[], datetime] | None = None,
        id_factory: Callable[[], str] | None = None,
    ) -> None:
        self._clock = clock or _utc_now
        self._id_factory = id_factory or (lambda: str(uuid.uuid4()))
        self._sessions: dict[str, AgentSession] = {}
        self._messages: dict[str, list[SessionMessage]] = {}
        self._stopped: set[str] = set()
        self._path = None if directory is None else Path(directory) / STORE_FILE
        if self._path is not None:
            self._load()

    def create(self, title: str) -> AgentSession:
        clean_title = _require_text(title, "session_empty_title")
        session = self._new_session(clean_title, parent_id=None, branch_from_message=None)
        self._sessions[session.id] = session
        self._messages[session.id] = []
        self._persist()
        return session

    def ensure(self, session_id: str, *, title: str = "run") -> AgentSession:
        clean_id = _require_text(session_id, "session_empty_id")
        existing = self._sessions.get(clean_id)
        if existing is not None:
            return existing
        clean_title = _require_text(title, "session_empty_title")
        now = self._now()
        session = AgentSession(id=clean_id, title=clean_title, created_at=now, updated_at=now)
        self._sessions[session.id] = session
        self._messages[session.id] = []
        self._persist()
        return session

    def get(self, session_id: str) -> AgentSession:
        session = self._sessions.get(session_id)
        if session is None:
            raise LookupError(f"session_not_found: {session_id}")
        return session

    def list_sessions(self) -> tuple[AgentSession, ...]:
        return tuple(sorted(self._sessions.values(), key=lambda session: session.created_at))

    def rename(self, session_id: str, title: str) -> AgentSession:
        clean_title = _require_text(title, "session_empty_title")
        session = self.get(session_id)
        renamed = replace(session, title=clean_title, updated_at=self._now())
        self._sessions[session_id] = renamed
        self._persist()
        return renamed

    def branch(self, session_id: str, from_seq: int) -> AgentSession:
        source = self.get(session_id)
        history = self._messages[session_id]
        if isinstance(from_seq, bool) or not isinstance(from_seq, int):
            raise ValueError(f"session_invalid_branch_seq: {from_seq!r}")
        if from_seq < 0 or from_seq > len(history):
            raise ValueError(f"session_invalid_branch_seq: {from_seq}")
        branch = self._new_session(
            f"{source.title} (branch)",
            parent_id=source.id,
            branch_from_message=from_seq if from_seq > 0 else None,
        )
        copied = [
            SessionMessage(seq=index, role=message.role, content=message.content, at=message.at)
            for index, message in enumerate(history[:from_seq], start=1)
        ]
        self._sessions[branch.id] = branch
        self._messages[branch.id] = copied
        self._persist()
        return branch

    def append_message(self, session_id: str, role: str, content: str) -> SessionMessage:
        session = self.get(session_id)
        if role not in MESSAGE_ROLES:
            raise ValueError(f"session_unknown_role: {role}")
        _require_text(content, "session_empty_message")
        history = self._messages[session_id]
        message = SessionMessage(
            seq=len(history) + 1,
            role=role,
            content=content,
            at=self._now(),
        )
        history.append(message)
        self._sessions[session_id] = replace(session, updated_at=message.at)
        self._persist()
        return message

    def messages(self, session_id: str) -> tuple[SessionMessage, ...]:
        self.get(session_id)
        return tuple(self._messages[session_id])

    def stop(self, session_id: str) -> None:
        self.get(session_id)
        self._stopped.add(session_id)
        self._persist()

    def is_stopped(self, session_id: str) -> bool:
        self.get(session_id)
        return session_id in self._stopped

    def enable(self, session_id: str) -> AgentSession:
        session = self.get(session_id)
        self._stopped.discard(session_id)
        updated = replace(session, updated_at=self._now())
        self._sessions[session_id] = updated
        self._persist()
        return updated

    def disable(self, session_id: str) -> AgentSession:
        session = self.get(session_id)
        self._stopped.add(session_id)
        updated = replace(session, updated_at=self._now())
        self._sessions[session_id] = updated
        self._persist()
        return updated

    def _new_session(
        self,
        title: str,
        *,
        parent_id: str | None,
        branch_from_message: int | None,
    ) -> AgentSession:
        now = self._now()
        session = AgentSession(
            id=self._id_factory(),
            title=title,
            created_at=now,
            updated_at=now,
            parent_id=parent_id,
            branch_from_message=branch_from_message,
        )
        if session.id in self._sessions:
            raise ValueError(f"session_duplicate_id: {session.id}")
        return session

    def _now(self) -> datetime:
        stamp = self._clock()
        if stamp.tzinfo is None:
            raise ValueError(f"session_requires_timezone_aware_clock: {stamp!r}")
        return stamp

    def _load(self) -> None:
        path = self._path
        if path is None or not path.exists():
            return
        try:
            document = json.loads(path.read_text(encoding="utf-8"))
        except json.JSONDecodeError as error:
            raise ValueError(f"session_store_corrupt: {path}") from error
        if not isinstance(document, dict):
            raise ValueError(f"session_store_corrupt: {path}")
        sessions = document.get("sessions")
        messages = document.get("messages")
        stopped = document.get("stopped")
        if not isinstance(sessions, list) or not isinstance(messages, dict) or not isinstance(stopped, list):
            raise ValueError(f"session_store_corrupt: {path}")
        for item in sessions:
            session = _session_from(item, path)
            self._sessions[session.id] = session
            self._messages[session.id] = []
        for session_id, entries in messages.items():
            if session_id not in self._sessions or not isinstance(entries, list):
                raise ValueError(f"session_store_corrupt: {path}")
            self._messages[session_id] = [_message_from(entry, path) for entry in entries]
        for session_id in stopped:
            if session_id not in self._sessions:
                raise ValueError(f"session_store_corrupt: {path}")
            self._stopped.add(session_id)

    def _persist(self) -> None:
        if self._path is None:
            return
        document = {
            "sessions": [_session_document(session) for session in self._sessions.values()],
            "messages": {
                session_id: [_message_document(message) for message in entries]
                for session_id, entries in self._messages.items()
            },
            "stopped": sorted(self._stopped),
        }
        self._path.parent.mkdir(parents=True, exist_ok=True)
        temporary = self._path.with_name(f"{self._path.name}.tmp")
        temporary.write_text(json.dumps(document, ensure_ascii=False), encoding="utf-8")
        os.replace(temporary, self._path)


def _session_document(session: AgentSession) -> dict[str, object]:
    return {
        "id": session.id,
        "title": session.title,
        "createdAt": session.created_at.isoformat(),
        "updatedAt": session.updated_at.isoformat(),
        "parentId": session.parent_id,
        "branchFromMessage": session.branch_from_message,
    }


def _message_document(message: SessionMessage) -> dict[str, object]:
    return {
        "seq": message.seq,
        "role": message.role,
        "content": message.content,
        "at": message.at.isoformat(),
    }


def _session_from(item: Any, path: Path) -> AgentSession:
    if not isinstance(item, dict):
        raise ValueError(f"session_store_corrupt: {path}")
    session_id = item.get("id")
    title = item.get("title")
    parent_id = item.get("parentId")
    branch_from_message = item.get("branchFromMessage")
    if not isinstance(session_id, str) or not session_id.strip() or not isinstance(title, str) or not title.strip():
        raise ValueError(f"session_store_corrupt: {path}")
    if parent_id is not None and not isinstance(parent_id, str):
        raise ValueError(f"session_store_corrupt: {path}")
    if branch_from_message is not None and (
        isinstance(branch_from_message, bool) or not isinstance(branch_from_message, int)
    ):
        raise ValueError(f"session_store_corrupt: {path}")
    return AgentSession(
        id=session_id,
        title=title,
        created_at=_timestamp(item.get("createdAt"), path),
        updated_at=_timestamp(item.get("updatedAt"), path),
        parent_id=parent_id,
        branch_from_message=branch_from_message,
    )


def _message_from(item: Any, path: Path) -> SessionMessage:
    if not isinstance(item, dict):
        raise ValueError(f"session_store_corrupt: {path}")
    seq = item.get("seq")
    role = item.get("role")
    content = item.get("content")
    if isinstance(seq, bool) or not isinstance(seq, int) or not isinstance(role, str) or role not in MESSAGE_ROLES:
        raise ValueError(f"session_store_corrupt: {path}")
    if not isinstance(content, str) or not content.strip():
        raise ValueError(f"session_store_corrupt: {path}")
    return SessionMessage(seq=seq, role=role, content=content, at=_timestamp(item.get("at"), path))


def _timestamp(value: Any, path: Path) -> datetime:
    if not isinstance(value, str):
        raise ValueError(f"session_store_corrupt: {path}")
    try:
        stamp = datetime.fromisoformat(value)
    except ValueError as error:
        raise ValueError(f"session_store_corrupt: {path}") from error
    if stamp.tzinfo is None:
        raise ValueError(f"session_store_corrupt: {path}")
    return stamp


def _require_text(value: str, code: str) -> str:
    if not isinstance(value, str) or not value.strip():
        raise ValueError(code)
    return value.strip()


def _utc_now() -> datetime:
    return datetime.now(UTC)
