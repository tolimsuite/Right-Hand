"""Background polling that executes due cron automations on a worker thread."""

from __future__ import annotations

import logging
import threading
from collections.abc import Callable

from .runner import AutomationRunner
from .store import Automation

_logger = logging.getLogger(__name__)

_THREAD_NAME = "automation-scheduler"


class AutomationScheduler:
    def __init__(
        self,
        runner: AutomationRunner,
        execute: Callable[[Automation], None],
        *,
        tick_seconds: float = 30.0,
    ) -> None:
        if isinstance(tick_seconds, bool) or not isinstance(tick_seconds, (int, float)):
            raise ValueError(f"automation_invalid_tick: {tick_seconds!r}")
        if tick_seconds <= 0:
            raise ValueError(f"automation_invalid_tick: {tick_seconds!r}")
        self._runner = runner
        self._execute = execute
        self._tick_seconds = float(tick_seconds)
        self._stop = threading.Event()
        self._thread: threading.Thread | None = None

    def start(self) -> None:
        if self._thread is not None:
            raise RuntimeError("automation_scheduler_already_started")
        self._thread = threading.Thread(
            target=self._loop, name=_THREAD_NAME, daemon=True
        )
        self._thread.start()

    def stop(self) -> None:
        self._stop.set()
        if self._thread is not None:
            self._thread.join()
            self._thread = None

    @property
    def running(self) -> bool:
        return self._thread is not None and self._thread.is_alive()

    def run_due(self) -> tuple[Automation, ...]:
        executed: list[Automation] = []
        for automation in self._runner.due():
            self._runner.mark_run(automation.name)
            try:
                self._execute(automation)
            except Exception:
                # One failing automation must not stop the scheduler or the other due entries.
                _logger.warning("automation run failed name=%s", automation.name, exc_info=True)
            executed.append(automation)
        return tuple(executed)

    def _loop(self) -> None:
        while not self._stop.wait(self._tick_seconds):
            self.run_due()
