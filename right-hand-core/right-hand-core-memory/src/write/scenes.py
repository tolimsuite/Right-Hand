"""L2 scene records grouped from L1 atoms, refreshed after consolidation under a delay and interval gate."""

from collections.abc import Sequence
from dataclasses import dataclass
from datetime import datetime, timedelta

from write import atoms as atom_store
from write.atoms import MemoryAtom, timestamp_or_now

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


def rebuild_scenes(session_id: str, *, now: datetime | None = None) -> list[SceneRecord]:
    stamp = timestamp_or_now(now)
    return _replace(session_id, stamp)


def refresh_scenes(session_id: str, *, now: datetime | None = None) -> list[SceneRecord]:
    if scenes_due(session_id, now=now):
        return rebuild_scenes(session_id, now=now)
    return scenes(session_id)


def scenes_due(
    session_id: str,
    *,
    now: datetime | None = None,
    delay_seconds: float = SCENE_REFRESH_DELAY_SECONDS,
    min_interval_seconds: float = SCENE_REFRESH_MIN_INTERVAL_SECONDS,
) -> bool:
    if delay_seconds < 0:
        raise ValueError(f"delay_seconds must not be negative: {delay_seconds}")
    if min_interval_seconds < 0:
        raise ValueError(f"min_interval_seconds must not be negative: {min_interval_seconds}")
    stamp = timestamp_or_now(now)
    atoms = atom_store.listed(session_id)
    if not atoms:
        return False
    latest_change = max(atom.updated_at for atom in atoms)
    not_before = latest_change + timedelta(seconds=delay_seconds)
    rebuilt_at = _rebuilt_at.get(session_id)
    if rebuilt_at is not None:
        not_before = max(not_before, rebuilt_at + timedelta(seconds=min_interval_seconds))
    return stamp >= not_before


def scenes(session_id: str) -> list[SceneRecord]:
    return sorted(_store.get(session_id, {}).values(), key=lambda record: (-record.priority, record.path))


def prune(session_id: str, *, now: datetime | None = None) -> int:
    stamp = timestamp_or_now(now)
    orphans = set(_store.get(session_id, {})) - _scene_names(atom_store.listed(session_id))
    _replace(session_id, stamp)
    return len(orphans)


def _replace(session_id: str, stamp: datetime) -> list[SceneRecord]:
    grouped: dict[str, list[MemoryAtom]] = {}
    for atom in atom_store.listed(session_id):
        grouped.setdefault(atom.scene_name, []).append(atom)
    _store[session_id] = {
        scene_name: _record(scene_name, atoms, stamp) for scene_name, atoms in grouped.items()
    }
    _rebuilt_at[session_id] = stamp
    return scenes(session_id)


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
