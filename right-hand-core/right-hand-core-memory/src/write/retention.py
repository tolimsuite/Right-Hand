"""Retention cleaner for the L0 log, the L1 atom store, and the derived L2/L3 documents."""

from __future__ import annotations

from dataclasses import dataclass
from datetime import UTC, datetime, timedelta
from typing import TYPE_CHECKING

from write import atoms as atom_store
from write import persona as persona_store
from write import scenes as scene_store
from write import store as message_log

if TYPE_CHECKING:
    from write.persistence import MemoryStore

MIN_RETAIN_L0 = 50
MIN_RETAIN_L1 = 20


@dataclass(frozen=True, slots=True)
class RetentionReport:
    cutoff: datetime
    removed_l0: int
    removed_l1: int
    skipped_l0: bool
    skipped_l1: bool
    removed_scenes: int = 0
    persona_rebuilt: bool = False


def clean(
    retention_days: int,
    *,
    session_id: str | None = None,
    now: datetime | None = None,
    min_retain_l0: int = MIN_RETAIN_L0,
    min_retain_l1: int = MIN_RETAIN_L1,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> RetentionReport:
    if retention_days < 1:
        raise ValueError(f"retention_days must be at least 1: {retention_days}")
    current = datetime.now(UTC) if now is None else now
    cutoff = _cutoff(current, retention_days)
    scope = {"store": store, "team_id": team_id, "agent_id": agent_id, "user_id": user_id}
    targets = (
        (session_id,)
        if session_id is not None
        else tuple(
            sorted(
                set(message_log.sessions(**scope)) | set(atom_store.sessions(**scope))
            )
        )
    )
    removed_l0 = 0
    removed_l1 = 0
    removed_scenes = 0
    persona_rebuilt = False
    skipped_l0 = False
    skipped_l1 = False
    for target in targets:
        l0_total = message_log.count(target, **scope)
        if 0 < l0_total <= min_retain_l0:
            skipped_l0 = True
        else:
            removed_l0 += message_log.drop_older_than(target, cutoff, **scope)
        l1_total = atom_store.count(target, **scope)
        if 0 < l1_total <= min_retain_l1:
            skipped_l1 = True
        else:
            removed_l1 += atom_store.drop_older_than(target, cutoff, **scope)
        removed_scenes += scene_store.prune(target, now=current, **scope)
        persona_rebuilt = persona_store.reconcile(target, now=current, **scope) or persona_rebuilt
    return RetentionReport(
        cutoff=cutoff,
        removed_l0=removed_l0,
        removed_l1=removed_l1,
        skipped_l0=skipped_l0,
        skipped_l1=skipped_l1,
        removed_scenes=removed_scenes,
        persona_rebuilt=persona_rebuilt,
    )


def _cutoff(now: datetime, retention_days: int) -> datetime:
    local_midnight = now.astimezone().replace(hour=0, minute=0, second=0, microsecond=0)
    return local_midnight - timedelta(days=retention_days - 1)
