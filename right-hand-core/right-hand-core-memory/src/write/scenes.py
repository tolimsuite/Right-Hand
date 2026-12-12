"""L2 scene records grouped from L1 atoms, refreshed after consolidation under a delay and interval gate."""

from __future__ import annotations

from collections.abc import Sequence
from dataclasses import dataclass, replace
from datetime import datetime, timedelta
from typing import TYPE_CHECKING

from write import atoms as atom_store
from write.atoms import MemoryAtom, timestamp_or_now

if TYPE_CHECKING:
    from write.persistence import MemoryStore

# Mirrors the reference pipeline's delay-after-L1 floor before L2 refresh.
SCENE_REFRESH_DELAY_SECONDS = 90
# Mirrors the reference pipeline's per-session minimum interval between L2 runs.
SCENE_REFRESH_MIN_INTERVAL_SECONDS = 900
SCENE_SUMMARY_ATOMS = 3
SCENE_SUMMARY_CHARS = 240
SCENE_TRUNCATION_MARKER = "…"

_store: dict[str, dict[str, "SceneRecord"]] = {}
_rebuilt_at: dict[str, datetime] = {}


@dataclass(frozen=True, slots=True)
class SceneRecord:
    path: str
    scene_name: str
    summary: str
    atom_versions: tuple[tuple[str, int], ...]
    updated_at: datetime
    priority: int


def rebuild_scenes(
    session_id: str,
    *,
    now: datetime | None = None,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[SceneRecord]:
    stamp = timestamp_or_now(now)
    if store is not None:
        records = _records(store.listed(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id), stamp)
        store.replace_scenes(
            session_id,
            records,
            now=stamp,
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )
        return store.scenes(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return _replace(session_id, stamp)


def refresh_scenes(
    session_id: str,
    *,
    now: datetime | None = None,
    delay_seconds: float = SCENE_REFRESH_DELAY_SECONDS,
    min_interval_seconds: float = SCENE_REFRESH_MIN_INTERVAL_SECONDS,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[SceneRecord]:
    if scenes_due(
        session_id,
        now=now,
        delay_seconds=delay_seconds,
        min_interval_seconds=min_interval_seconds,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    ):
        return rebuild_scenes(session_id, now=now, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return scenes(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)


def scenes_due(
    session_id: str,
    *,
    now: datetime | None = None,
    delay_seconds: float = SCENE_REFRESH_DELAY_SECONDS,
    min_interval_seconds: float = SCENE_REFRESH_MIN_INTERVAL_SECONDS,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> bool:
    if delay_seconds < 0:
        raise ValueError(f"delay_seconds must not be negative: {delay_seconds}")
    if min_interval_seconds < 0:
        raise ValueError(f"min_interval_seconds must not be negative: {min_interval_seconds}")
    stamp = timestamp_or_now(now)
    atoms = atom_store.listed(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)
    if not atoms:
        return False
    latest_change = max(atom.updated_at for atom in atoms)
    rebuilt = rebuilt_at(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)
    not_before = latest_change + timedelta(seconds=delay_seconds)
    if rebuilt is not None:
        not_before = max(not_before, rebuilt + timedelta(seconds=min_interval_seconds))
    return stamp >= not_before


def scenes(
    session_id: str,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[SceneRecord]:
    if store is not None:
        return store.scenes(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return sorted(_store.get(session_id, {}).values(), key=lambda record: (-record.priority, record.path))


def rebuilt_at(
    session_id: str,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> datetime | None:
    if store is not None:
        return store.rebuilt_at(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return _rebuilt_at.get(session_id)


def prune(
    session_id: str,
    *,
    now: datetime | None = None,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> int:
    stamp = timestamp_or_now(now)
    scope = {"store": store, "team_id": team_id, "agent_id": agent_id, "user_id": user_id}
    orphans = {record.scene_name for record in scenes(session_id, **scope)} - _scene_names(
        atom_store.listed(session_id, **scope)
    )
    rebuild_scenes(session_id, now=stamp, **scope)
    return len(orphans)


def _replace(session_id: str, stamp: datetime) -> list[SceneRecord]:
    previous = _store.get(session_id, {})
    records: dict[str, SceneRecord] = {}
    for record in _records(atom_store.listed(session_id), stamp):
        prior = previous.get(record.scene_name)
        if prior is not None and _content_key(prior) == _content_key(record):
            record = replace(record, updated_at=prior.updated_at)
        records[record.scene_name] = record
    _store[session_id] = records
    _rebuilt_at[session_id] = stamp
    return scenes(session_id)


def _content_key(record: SceneRecord) -> tuple[object, ...]:
    return record.path, record.summary, record.atom_versions, record.priority


def _records(atoms: Sequence[MemoryAtom], stamp: datetime) -> list[SceneRecord]:
    grouped: dict[str, list[MemoryAtom]] = {}
    for atom in atoms:
        grouped.setdefault(atom.scene_name, []).append(atom)
    return [_record(scene_name, members, stamp) for scene_name, members in grouped.items()]


def _scene_names(atoms: Sequence[MemoryAtom]) -> set[str]:
    return {atom.scene_name for atom in atoms}


def _record(scene_name: str, atoms: list[MemoryAtom], stamp: datetime) -> SceneRecord:
    ordered = sorted(atoms, key=lambda atom: (-atom.priority, atom.atom_id))
    summary = " · ".join(atom.content for atom in ordered[:SCENE_SUMMARY_ATOMS])
    if len(summary) > SCENE_SUMMARY_CHARS:
        summary = summary[: SCENE_SUMMARY_CHARS - len(SCENE_TRUNCATION_MARKER)].rstrip()
        summary += SCENE_TRUNCATION_MARKER
    return SceneRecord(
        path=f"scenes/{scene_name}.md",
        scene_name=scene_name,
        summary=summary,
        atom_versions=tuple(sorted((atom.atom_id, atom.version) for atom in atoms)),
        updated_at=stamp,
        priority=max(atom.priority for atom in atoms),
    )
