"""Caller-driven memory maintenance: consolidation, scene refresh, persona rebuild, and daily retention."""

from __future__ import annotations

import logging
import threading
from collections.abc import Callable
from dataclasses import dataclass
from datetime import UTC, datetime
from typing import TYPE_CHECKING

from write import atoms as atom_store
from write import consolidate
from write import persona as persona_store
from write import retention
from write import scenes as scene_store
from write import store as message_log
from write.retention import MIN_RETAIN_L0, MIN_RETAIN_L1, RetentionReport

if TYPE_CHECKING:
    from write.extraction import AtomExtractor
    from write.persistence import MemoryStore

DEFAULT_RETENTION_DAYS = 30
DEFAULT_CONSOLIDATE_EVERY_N = 5
DEFAULT_CONSOLIDATE_IDLE_SECONDS = 30.0
DEFAULT_SCENE_DELAY_SECONDS = 10.0
DEFAULT_SCENE_MIN_INTERVAL_SECONDS = 900.0
DEFAULT_SCENE_MAX_INTERVAL_SECONDS = 3600.0
DEFAULT_PERSONA_EVERY_N = 50
DEFAULT_TICK_SECONDS = 60.0
RETENTION_STATE_SESSION = "*"
RETENTION_STATE_KEY = "retention_last_date"
_STOP_TIMEOUT_SECONDS = 5.0

_logger = logging.getLogger(__name__)


@dataclass(frozen=True, slots=True)
class MaintenanceReport:
    at: datetime
    consolidated: tuple[str, ...]
    refreshed_scenes: tuple[str, ...]
    rebuilt_personas: tuple[str, ...]
    retention: RetentionReport | None


class MemoryMaintenance:
    def __init__(
        self,
        *,
        clock: Callable[[], datetime] | None = None,
        store: MemoryStore | None = None,
        extractor: AtomExtractor | None = None,
        retention_days: int = DEFAULT_RETENTION_DAYS,
        consolidate_every_n: int = DEFAULT_CONSOLIDATE_EVERY_N,
        consolidate_idle_seconds: float = DEFAULT_CONSOLIDATE_IDLE_SECONDS,
        scene_delay_seconds: float = DEFAULT_SCENE_DELAY_SECONDS,
        scene_min_interval_seconds: float = DEFAULT_SCENE_MIN_INTERVAL_SECONDS,
        scene_max_interval_seconds: float = DEFAULT_SCENE_MAX_INTERVAL_SECONDS,
        persona_every_n: int = DEFAULT_PERSONA_EVERY_N,
        min_retain_l0: int = MIN_RETAIN_L0,
        min_retain_l1: int = MIN_RETAIN_L1,
        team_id: str = "*",
        agent_id: str = "*",
        user_id: str = "*",
    ) -> None:
        if retention_days < 1:
            raise ValueError(f"retention_days must be at least 1: {retention_days}")
        if scene_max_interval_seconds < scene_min_interval_seconds:
            raise ValueError(
                f"scene_max_interval_seconds must not be below the minimum interval: {scene_max_interval_seconds}"
            )
        self._clock = (lambda: datetime.now(UTC)) if clock is None else clock
        self._store = store
        self._extractor = extractor
        self._retention_days = retention_days
        self._consolidate_every_n = consolidate_every_n
        self._consolidate_idle_seconds = consolidate_idle_seconds
        self._scene_delay_seconds = scene_delay_seconds
        self._scene_min_interval_seconds = scene_min_interval_seconds
        self._scene_max_interval_seconds = scene_max_interval_seconds
        self._persona_every_n = persona_every_n
        self._min_retain_l0 = min_retain_l0
        self._min_retain_l1 = min_retain_l1
        self._team_id = team_id
        self._agent_id = agent_id
        self._user_id = user_id
        self._last_retention_date = None
        self._thread: threading.Thread | None = None
        self._stop = threading.Event()

    def run_due(self, now: datetime | None = None) -> MaintenanceReport:
        stamp = self._clock() if now is None else now
        if stamp.tzinfo is None:
            raise ValueError(f"maintenance requires a timezone-aware timestamp: {now!r}")
        consolidated: list[str] = []
        refreshed: list[str] = []
        rebuilt: list[str] = []
        for session in self._sessions():
            if consolidate.should_consolidate(
                session,
                now=stamp,
                every_n=self._consolidate_every_n,
                idle_seconds=self._consolidate_idle_seconds,
                **self._scope(),
            ):
                consolidate.consolidate(session, now=stamp, extractor=self._extractor, **self._scope())
                consolidated.append(session)
            if self._scenes_due(session, stamp):
                scene_store.rebuild_scenes(session, now=stamp, **self._scope())
                refreshed.append(session)
            if persona_store.persona_due(session, now=stamp, every_n=self._persona_every_n, **self._scope()):
                persona_store.rebuild_persona(session, now=stamp, **self._scope())
                rebuilt.append(session)
        retention_report: RetentionReport | None = None
        if self._retention_due(stamp):
            retention_report = retention.clean(
                self._retention_days,
                now=stamp,
                min_retain_l0=self._min_retain_l0,
                min_retain_l1=self._min_retain_l1,
                **self._scope(),
            )
            self._mark_retention(stamp)
        _logger.debug(
            "memory maintenance tick consolidated=%d scenes=%d personas=%d retention=%s",
            len(consolidated),
            len(refreshed),
            len(rebuilt),
            retention_report is not None,
        )
        return MaintenanceReport(
            at=stamp,
            consolidated=tuple(consolidated),
            refreshed_scenes=tuple(refreshed),
            rebuilt_personas=tuple(rebuilt),
            retention=retention_report,
        )

    def start(self, interval_seconds: float = DEFAULT_TICK_SECONDS) -> None:
        if interval_seconds <= 0:
            raise ValueError(f"interval_seconds must be positive: {interval_seconds}")
        if self._thread is not None:
            raise RuntimeError("memory maintenance already started")
        self._stop.clear()
        self._thread = threading.Thread(target=self._loop, args=(interval_seconds,), name="memory-maintenance", daemon=True)
        self._thread.start()

    def stop(self) -> None:
        if self._thread is None:
            return
        self._stop.set()
        self._thread.join(timeout=_STOP_TIMEOUT_SECONDS)
        self._thread = None

    def _loop(self, interval_seconds: float) -> None:
        while not self._stop.wait(interval_seconds):
            try:
                self.run_due()
            except Exception:
                _logger.exception("memory maintenance tick failed")

    def _scope(self) -> dict[str, object]:
        return {
            "store": self._store,
            "team_id": self._team_id,
            "agent_id": self._agent_id,
            "user_id": self._user_id,
        }

    def _sessions(self) -> tuple[str, ...]:
        if self._store is not None:
            return tuple(
                sorted(
                    set(self._store.sessions(team_id=self._team_id, agent_id=self._agent_id, user_id=self._user_id))
                    | set(
                        self._store.atom_sessions(
                            team_id=self._team_id, agent_id=self._agent_id, user_id=self._user_id
                        )
                    )
                )
            )
        return tuple(sorted(set(message_log.sessions()) | set(atom_store.sessions())))

    def _scenes_due(self, session_id: str, stamp: datetime) -> bool:
        scope = self._scope()
        if scene_store.scenes_due(
            session_id,
            now=stamp,
            delay_seconds=self._scene_delay_seconds,
            min_interval_seconds=self._scene_min_interval_seconds,
            **scope,
        ):
            return True
        atoms = atom_store.listed(session_id, **scope)
        if not atoms:
            return False
        anchor = scene_store.rebuilt_at(session_id, **scope)
        if anchor is None:
            anchor = max(atom.updated_at for atom in atoms)
        return (stamp - anchor).total_seconds() >= self._scene_max_interval_seconds

    def _retention_due(self, stamp: datetime) -> bool:
        today = stamp.astimezone().date()
        last_seen = self._last_retention_date
        if self._store is not None:
            stored = self._store.read_state(
                RETENTION_STATE_SESSION,
                RETENTION_STATE_KEY,
                team_id=self._team_id,
                agent_id=self._agent_id,
                user_id=self._user_id,
            )
            last_seen = None if stored is None else datetime.fromisoformat(stored).astimezone().date()
        return last_seen != today

    def _mark_retention(self, stamp: datetime) -> None:
        self._last_retention_date = stamp.astimezone().date()
        if self._store is not None:
            self._store.write_state(
                RETENTION_STATE_SESSION,
                RETENTION_STATE_KEY,
                stamp.astimezone(UTC).isoformat(),
                team_id=self._team_id,
                agent_id=self._agent_id,
                user_id=self._user_id,
            )
