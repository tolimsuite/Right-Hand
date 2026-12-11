"""Minute-granularity automation scheduler without background threads."""

from __future__ import annotations

from collections.abc import Callable
from datetime import UTC, datetime

from automations.store import Automation, AutomationStore


class AutomationRunner:
    def __init__(self, store: AutomationStore, *, clock: Callable[[], datetime] | None = None) -> None:
        self._store = store
        self._clock = clock or _utc_now
        self._last_run: dict[str, datetime] = {}

    def due(self, now: datetime | None = None) -> tuple[Automation, ...]:
        minute = _minute(self._stamp(now))
        due: list[Automation] = []
        for automation in self._store.list():
            if not automation.enabled or not automation.cron.matches(minute):
                continue
            last_run = self._last_run.get(automation.name)
            if last_run is not None and _minute(last_run) == minute:
                continue
            due.append(automation)
        return tuple(due)

    def mark_run(self, name: str, now: datetime | None = None) -> datetime:
        self._store.get(name)
        stamp = self._stamp(now)
        self._last_run[name] = stamp
        return stamp

    def last_run(self, name: str) -> datetime | None:
        self._store.get(name)
        return self._last_run.get(name)

    def _stamp(self, now: datetime | None) -> datetime:
        stamp = self._clock() if now is None else now
        if stamp.tzinfo is None:
            raise ValueError(f"automation_requires_timezone_aware_timestamp: {stamp!r}")
        return stamp


def _minute(stamp: datetime) -> datetime:
    return stamp.replace(second=0, microsecond=0)


def _utc_now() -> datetime:
    return datetime.now(UTC)
