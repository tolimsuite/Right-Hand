"""In-memory session registry and per-session message log."""

from __future__ import annotations

import uuid
from collections.abc import Callable
from dataclasses import dataclass, replace
from datetime import UTC, datetime

MESSAGE_ROLES = frozenset({"system", "user", "assistant", "tool", "subagent"})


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
        *,
        clock: Callable[[], datetime] | None = None,
        id_factory: Callable[[], str] | None = None,
    ) -> None:
        self._clock = clock or _utc_now
        self._id_factory = id_factory or (lambda: str(uuid.uuid4()))
        self._sessions: dict[str, AgentSession] = {}
        self._messages: dict[str, list[SessionMessage]] = {}
        self._stopped: set[str] = set()

    def create(self, title: str) -> AgentSession:
        clean_title = _require_text(title, "session_empty_title")
        session = self._new_session(clean_title, parent_id=None, branch_from_message=None)
        self._sessions[session.id] = session
        self._messages[session.id] = []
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
        return message

    def messages(self, session_id: str) -> tuple[SessionMessage, ...]:
        self.get(session_id)
        return tuple(self._messages[session_id])

    def stop(self, session_id: str) -> None:
        self.get(session_id)
        self._stopped.add(session_id)

    def is_stopped(self, session_id: str) -> bool:
        self.get(session_id)
        return session_id in self._stopped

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


def _require_text(value: str, code: str) -> str:
    if not isinstance(value, str) or not value.strip():
        raise ValueError(code)
    return value.strip()


def _utc_now() -> datetime:
    return datetime.now(UTC)
