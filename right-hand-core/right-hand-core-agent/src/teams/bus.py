"""In-memory agent-to-agent mailboxes with optional membership enforcement."""

from __future__ import annotations

from collections.abc import Callable, Iterable
from dataclasses import dataclass
from datetime import UTC, datetime


@dataclass(frozen=True, slots=True)
class A2AMessage:
    sender: str
    recipient: str
    text: str
    at: datetime


class A2ABus:
    def __init__(
        self,
        *,
        members: Iterable[str] | None = None,
        clock: Callable[[], datetime] | None = None,
    ) -> None:
        self._clock = clock or _utc_now
        self._members = None if members is None else frozenset(members)
        self._mailboxes: dict[str, list[A2AMessage]] = {}

    def send(self, sender: str, recipient: str, text: str) -> A2AMessage:
        self._require_member(sender)
        self._require_member(recipient)
        if not isinstance(text, str) or not text.strip():
            raise ValueError("a2a_empty_message")
        message = A2AMessage(sender=sender, recipient=recipient, text=text, at=self._now())
        self._mailboxes.setdefault(recipient, []).append(message)
        return message

    def drain(self, recipient: str) -> list[A2AMessage]:
        self._require_member(recipient)
        return self._mailboxes.pop(recipient, [])

    def pending(self, recipient: str) -> tuple[A2AMessage, ...]:
        self._require_member(recipient)
        return tuple(self._mailboxes.get(recipient, []))

    def _require_member(self, name: str) -> None:
        if not isinstance(name, str) or not name.strip():
            raise ValueError("a2a_empty_member")
        if self._members is not None and name not in self._members:
            raise LookupError(f"a2a_unknown_member: {name}")

    def _now(self) -> datetime:
        stamp = self._clock()
        if stamp.tzinfo is None:
            raise ValueError(f"a2a_requires_timezone_aware_clock: {stamp!r}")
        return stamp


def _utc_now() -> datetime:
    return datetime.now(UTC)
