"""Append-only L0 message log held in process memory."""

from dataclasses import dataclass
from datetime import UTC, datetime

_log: dict[str, list["MemoryEntry"]] = {}
_sequence: dict[str, int] = {}


@dataclass(frozen=True, slots=True)
class MemoryEntry:
    message: str
    at: datetime
    priority: int
    message_id: str


def append(session_id: str, message: str, priority: int = 50, *, at: datetime | None = None) -> MemoryEntry:
    stamp = datetime.now(UTC) if at is None else at
    if stamp.tzinfo is None:
        raise ValueError(f"append requires a timezone-aware timestamp: {at!r}")
    sequence = _sequence.get(session_id, 0) + 1
    _sequence[session_id] = sequence
    entry = MemoryEntry(message=message, at=stamp, priority=priority, message_id=f"m{sequence:05d}")
    _log.setdefault(session_id, []).append(entry)
    return entry


def recent(session_id: str, limit: int) -> list[MemoryEntry]:
    if limit <= 0:
        return []
    return _log.get(session_id, [])[-limit:]


def messages(session_id: str) -> list[MemoryEntry]:
    return list(_log.get(session_id, []))


def count(session_id: str) -> int:
    return len(_log.get(session_id, []))


def sessions() -> tuple[str, ...]:
    return tuple(_log)


def drop_older_than(session_id: str, cutoff: datetime) -> int:
    entries = _log.get(session_id, [])
    kept = [entry for entry in entries if entry.at >= cutoff]
    removed = len(entries) - len(kept)
    if removed > 0:
        _log[session_id] = kept
    return removed
