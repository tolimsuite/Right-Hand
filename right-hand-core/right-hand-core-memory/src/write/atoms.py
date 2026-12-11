"""L1 memory atoms and the in-process atom store with a durable-store delegate."""

from __future__ import annotations

from collections.abc import Iterable
from dataclasses import dataclass
from datetime import UTC, datetime
from typing import TYPE_CHECKING, Literal

if TYPE_CHECKING:
    from write.persistence import MemoryStore

AtomKind = Literal["persona", "episodic", "instruction"]
ATOM_KINDS: tuple[AtomKind, ...] = ("persona", "episodic", "instruction")

_store: dict[str, dict[str, "MemoryAtom"]] = {}


def timestamp_or_now(now: datetime | None) -> datetime:
    stamp = datetime.now(UTC) if now is None else now
    if stamp.tzinfo is None:
        raise ValueError(f"timestamp must be timezone-aware: {now!r}")
    return stamp


@dataclass(frozen=True, slots=True)
class MemoryAtom:
    atom_id: str
    session_id: str
    kind: AtomKind
    content: str
    priority: int
    scene_name: str
    source_message_ids: tuple[str, ...]
    timestamps: tuple[str, ...]
    version: int
    created_at: datetime
    updated_at: datetime


def put(
    atom: MemoryAtom,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> None:
    if store is not None:
        store.put(atom, team_id=team_id, agent_id=agent_id, user_id=user_id)
        return
    _store.setdefault(atom.session_id, {})[atom.atom_id] = atom


def get(
    session_id: str,
    atom_id: str,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> MemoryAtom | None:
    if store is not None:
        return store.get(session_id, atom_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return _store.get(session_id, {}).get(atom_id)


def listed(
    session_id: str,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[MemoryAtom]:
    if store is not None:
        return store.listed(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return list(_store.get(session_id, {}).values())


def remove(
    session_id: str,
    atom_ids: Iterable[str],
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> int:
    if store is not None:
        return store.remove(session_id, tuple(atom_ids), team_id=team_id, agent_id=agent_id, user_id=user_id)
    session_atoms = _store.get(session_id, {})
    removed = 0
    for atom_id in atom_ids:
        if session_atoms.pop(atom_id, None) is not None:
            removed += 1
    return removed


def count(
    session_id: str,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> int:
    if store is not None:
        return store.atom_count(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return len(_store.get(session_id, {}))


def sessions(
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> tuple[str, ...]:
    if store is not None:
        return store.atom_sessions(team_id=team_id, agent_id=agent_id, user_id=user_id)
    return tuple(_store)


def drop_older_than(
    session_id: str,
    cutoff: datetime,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> int:
    if store is not None:
        return store.drop_atoms_older_than(session_id, cutoff, team_id=team_id, agent_id=agent_id, user_id=user_id)
    session_atoms = _store.get(session_id, {})
    expired = [atom_id for atom_id, atom in session_atoms.items() if atom.updated_at < cutoff]
    return remove(session_id, expired)
