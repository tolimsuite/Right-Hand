"""L1 memory atoms and the in-process atom store."""

from collections.abc import Iterable
from dataclasses import dataclass
from datetime import UTC, datetime
from typing import Literal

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


def put(atom: MemoryAtom) -> None:
    _store.setdefault(atom.session_id, {})[atom.atom_id] = atom


def get(session_id: str, atom_id: str) -> MemoryAtom | None:
    return _store.get(session_id, {}).get(atom_id)


def listed(session_id: str) -> list[MemoryAtom]:
    return list(_store.get(session_id, {}).values())


def remove(session_id: str, atom_ids: Iterable[str]) -> int:
    session_atoms = _store.get(session_id, {})
    removed = 0
    for atom_id in atom_ids:
        if session_atoms.pop(atom_id, None) is not None:
            removed += 1
    return removed


def count(session_id: str) -> int:
    return len(_store.get(session_id, {}))


def sessions() -> tuple[str, ...]:
    return tuple(_store)


def drop_older_than(session_id: str, cutoff: datetime) -> int:
    session_atoms = _store.get(session_id, {})
    expired = [atom_id for atom_id, atom in session_atoms.items() if atom.updated_at < cutoff]
    return remove(session_id, expired)
