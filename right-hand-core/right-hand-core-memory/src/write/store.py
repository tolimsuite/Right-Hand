"""Append-only L0 message log held in process memory or delegated to a durable store."""

from __future__ import annotations

from dataclasses import dataclass
from datetime import UTC, datetime
from typing import TYPE_CHECKING

if TYPE_CHECKING:
    from write.persistence import MemoryStore

_log: dict[str, list["MemoryEntry"]] = {}
_sequence: dict[str, int] = {}


@dataclass(frozen=True, slots=True)
class MemoryEntry:
    message: str
    at: datetime
    priority: int
    message_id: str
    role: str = "user"


def append(
    session_id: str,
    message: str,
    priority: int = 50,
    *,
    at: datetime | None = None,
    role: str = "user",
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> MemoryEntry:
    if store is not None:
        return store.append(
            session_id,
            message,
            priority,
            at=at,
            role=role,
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )
    stamp = datetime.now(UTC) if at is None else at
    if stamp.tzinfo is None:
        raise ValueError(f"append requires a timezone-aware timestamp: {at!r}")
    sequence = _sequence.get(session_id, 0) + 1
    _sequence[session_id] = sequence
    entry = MemoryEntry(message=message, at=stamp, priority=priority, message_id=f"m{sequence:05d}", role=role)
    _log.setdefault(session_id, []).append(entry)
    return entry


def recent(
    session_id: str,
    limit: int,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[MemoryEntry]:
    if store is not None:
        return store.recent(session_id, limit, team_id=team_id, agent_id=agent_id, user_id=user_id)
    if limit <= 0:
        return []
    return _log.get(session_id, [])[-limit:]


def messages(
    session_id: str,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[MemoryEntry]:
    if store is not None:
        return store.messages(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return list(_log.get(session_id, []))


def count(
    session_id: str,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> int:
    if store is not None:
        return store.count(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return len(_log.get(session_id, []))


def sessions(
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> tuple[str, ...]:
    if store is not None:
        return store.sessions(team_id=team_id, agent_id=agent_id, user_id=user_id)
    return tuple(_log)


def drop_older_than(
    session_id: str,
    cutoff: datetime,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> int:
    if store is not None:
        return store.drop_older_than(session_id, cutoff, team_id=team_id, agent_id=agent_id, user_id=user_id)
    entries = _log.get(session_id, [])
    kept = [entry for entry in entries if entry.at >= cutoff]
    removed = len(entries) - len(kept)
    if removed > 0:
        _log[session_id] = kept
    return removed
