"""In-memory steering inbox drained by a running agent turn."""

from __future__ import annotations

from collections.abc import Callable
from dataclasses import dataclass
from datetime import UTC, datetime


@dataclass(frozen=True, slots=True)
class SteerNote:
    text: str
    at: datetime


class SessionRunQueue:
    def __init__(self, *, clock: Callable[[], datetime] | None = None) -> None:
        self._clock = clock or _utc_now
        self._notes: dict[str, list[SteerNote]] = {}

    def enqueue(self, session_id: str, steer_text: str) -> SteerNote:
        if not isinstance(session_id, str) or not session_id.strip():
            raise ValueError("steer_empty_session_id")
        if not isinstance(steer_text, str) or not steer_text.strip():
            raise ValueError("steer_empty_text")
        note = SteerNote(text=steer_text.strip(), at=self._now())
        self._notes.setdefault(session_id, []).append(note)
        return note

    def drain(self, session_id: str) -> list[SteerNote]:
        return self._notes.pop(session_id, [])

    def cancel(self, session_id: str) -> int:
        return len(self._notes.pop(session_id, []))

    def pending(self, session_id: str) -> tuple[SteerNote, ...]:
        return tuple(self._notes.get(session_id, []))

    def _now(self) -> datetime:
        stamp = self._clock()
        if stamp.tzinfo is None:
            raise ValueError(f"steer_requires_timezone_aware_clock: {stamp!r}")
        return stamp


def _utc_now() -> datetime:
    return datetime.now(UTC)
