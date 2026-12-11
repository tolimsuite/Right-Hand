"""L3 persona document composed from persona and instruction atoms behind a change-count and interval gate."""

from __future__ import annotations

from dataclasses import dataclass, replace
from datetime import datetime, timedelta
from typing import TYPE_CHECKING

from write import atoms as atom_store
from write.atoms import MemoryAtom, timestamp_or_now

if TYPE_CHECKING:
    from write.persistence import MemoryStore

# Mirrors the reference persona trigger threshold (persona.triggerEveryN).
PERSONA_TRIGGER_EVERY_N = 50
# Mirrors the reference max-interval guarantee between L2/L3 runs (pipeline.l2MaxIntervalSeconds).
PERSONA_MAX_INTERVAL_SECONDS = 3600
PERSONA_MAX_CHARS = 2000
PERSONA_TRUNCATION_MARKER = "…[truncated]"
_PERSONA_HEADING = "# Persona"
_SOURCE_KINDS = ("persona", "instruction")

_store: dict[str, "PersonaRecord"] = {}


@dataclass(frozen=True, slots=True)
class PersonaRecord:
    session_id: str
    content: str
    version: int
    source_atom_versions: tuple[tuple[str, int], ...]
    updated_at: datetime


def rebuild_persona(
    session_id: str,
    *,
    now: datetime | None = None,
    max_chars: int = PERSONA_MAX_CHARS,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> PersonaRecord | None:
    if max_chars < 1:
        raise ValueError(f"max_chars must be at least 1: {max_chars}")
    stamp = timestamp_or_now(now)
    scope = {"store": store, "team_id": team_id, "agent_id": agent_id, "user_id": user_id}
    sources = _sources(session_id, **scope)
    previous = persona(session_id, **scope)
    if not sources:
        if store is not None:
            store.drop_persona(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
        else:
            _store.pop(session_id, None)
        return None
    content = _compose(sources, max_chars)
    source_versions = tuple(sorted((atom.atom_id, atom.version) for atom in sources))
    if previous is not None and previous.content == content:
        record = replace(previous, source_atom_versions=source_versions, updated_at=stamp)
    else:
        version = 1 if previous is None else previous.version + 1
        record = PersonaRecord(
            session_id=session_id,
            content=content,
            version=version,
            source_atom_versions=source_versions,
            updated_at=stamp,
        )
    if store is not None:
        store.put_persona(
            record,
            expected_version=0 if previous is None else previous.version,
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )
        return record
    _store[session_id] = record
    return record


def persona(
    session_id: str,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> PersonaRecord | None:
    if store is not None:
        return store.persona(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return _store.get(session_id)


def persona_due(
    session_id: str,
    *,
    now: datetime | None = None,
    every_n: int = PERSONA_TRIGGER_EVERY_N,
    interval_seconds: float = PERSONA_MAX_INTERVAL_SECONDS,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> bool:
    if every_n < 1:
        raise ValueError(f"every_n must be at least 1: {every_n}")
    if interval_seconds < 0:
        raise ValueError(f"interval_seconds must not be negative: {interval_seconds}")
    stamp = timestamp_or_now(now)
    sources = _sources(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)
    if not sources:
        return False
    record = persona(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)
    if record is None:
        return True
    recorded = dict(record.source_atom_versions)
    changed = sum(1 for atom in sources if recorded.get(atom.atom_id) != atom.version)
    if changed >= every_n:
        return True
    return (stamp - record.updated_at).total_seconds() >= interval_seconds


def reconcile(
    session_id: str,
    *,
    now: datetime | None = None,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> bool:
    scope = {"store": store, "team_id": team_id, "agent_id": agent_id, "user_id": user_id}
    record = persona(session_id, **scope)
    if record is None:
        return False
    current = tuple(sorted((atom.atom_id, atom.version) for atom in _sources(session_id, **scope)))
    if record.source_atom_versions == current:
        return False
    rebuild_persona(session_id, now=now, **scope)
    return True


def _sources(
    session_id: str,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[MemoryAtom]:
    atoms = [
        atom
        for atom in atom_store.listed(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)
        if atom.kind in _SOURCE_KINDS
    ]
    return sorted(atoms, key=lambda atom: (-atom.priority, atom.atom_id))


def _compose(sources: list[MemoryAtom], max_chars: int) -> str:
    bullets: list[str] = []
    seen: set[str] = set()
    for atom in sources:
        key = atom.content.lower()
        if key in seen:
            continue
        seen.add(key)
        bullets.append(f"- [{atom.kind}] {atom.content}")
    text = f"{_PERSONA_HEADING}\n\n" + "\n".join(bullets)
    if len(text) <= max_chars:
        return text
    if max_chars <= len(PERSONA_TRUNCATION_MARKER):
        return PERSONA_TRUNCATION_MARKER[:max_chars]
    return text[: max_chars - len(PERSONA_TRUNCATION_MARKER)].rstrip() + PERSONA_TRUNCATION_MARKER
