"""Memory maintenance ticked across every stored scope instead of the default scope alone."""

from __future__ import annotations

import logging
import threading
from collections.abc import Callable
from datetime import datetime
from typing import TYPE_CHECKING

from write.scheduler import DEFAULT_TICK_SECONDS, MaintenanceReport, MemoryMaintenance

if TYPE_CHECKING:
    from write.extraction import AtomExtractor
    from write.persistence import MemoryStore

_logger = logging.getLogger(__name__)

THREAD_NAME = "memory-maintenance"


class ScopedMemoryMaintenance:
    def __init__(
        self,
        *,
        store: MemoryStore,
        extractor: AtomExtractor | None = None,
        clock: Callable[[], datetime] | None = None,
    ) -> None:
        self._store = store
        self._extractor = extractor
        self._clock = clock
        self._thread: threading.Thread | None = None
        self._stop = threading.Event()

    def run_due(self, now: datetime | None = None) -> tuple[MaintenanceReport, ...]:
        reports: list[MaintenanceReport] = []
        for team_id, agent_id, user_id in self._store.list_scopes():
            maintenance = MemoryMaintenance(
                clock=self._clock,
                store=self._store,
                extractor=self._extractor,
                team_id=team_id,
                agent_id=agent_id,
                user_id=user_id,
            )
            reports.append(maintenance.run_due(now))
        return tuple(reports)

    def start(self, interval_seconds: float = DEFAULT_TICK_SECONDS) -> None:
        if interval_seconds <= 0:
            raise ValueError(f"interval_seconds must be positive: {interval_seconds}")
        if self._thread is not None:
            raise RuntimeError("memory maintenance already started")
        self._stop.clear()
        self._thread = threading.Thread(target=self._loop, args=(interval_seconds,), name=THREAD_NAME, daemon=True)
        self._thread.start()

    def stop(self) -> None:
        if self._thread is None:
            return
        self._stop.set()
        self._thread.join()
        self._thread = None

    @property
    def running(self) -> bool:
        return self._thread is not None and self._thread.is_alive()

    def _loop(self, interval_seconds: float) -> None:
        while not self._stop.wait(interval_seconds):
            try:
                self.run_due()
            except Exception:
                _logger.exception("memory maintenance tick failed")
