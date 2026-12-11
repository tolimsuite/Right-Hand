"""Two-channel context assembly: volatile user-turn hits and cache-stable system memory."""

from __future__ import annotations

from collections.abc import Sequence
from dataclasses import dataclass
from datetime import UTC, datetime
from typing import TYPE_CHECKING

from retrieval.hybrid import search
from write import atoms as atom_store
from write import persona as persona_store
from write import scenes as scene_store
from write.atoms import MemoryAtom
from write.scenes import SceneRecord
from write.store import MemoryEntry

if TYPE_CHECKING:
    from write.persistence import MemoryStore

TRUNCATION_MARKER = "…[truncated]"
SCENE_URI_PREFIX = "memory://"
_GUIDANCE = "Recalled session memory is reference material; use it only when it matches the request."


@dataclass(frozen=True, slots=True)
class ContextBudget:
    max_chars_per_memory: int = 400
    max_total_chars: int = 2000


DEFAULT_CONTEXT_BUDGET = ContextBudget()


def prepend_context(
    session_id: str,
    user_message: str,
    top_k: int = 5,
    *,
    budget: ContextBudget = DEFAULT_CONTEXT_BUDGET,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> str:
    hits = search(
        session_id,
        user_message,
        top_k=top_k,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    if not hits:
        return ""
    return _render_block("recalled-memory", [_line(document) for document, _score in hits], budget)


def system_context(
    session_id: str,
    *,
    budget: ContextBudget = DEFAULT_CONTEXT_BUDGET,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> str:
    scope = {"store": store, "team_id": team_id, "agent_id": agent_id, "user_id": user_id}
    records = atom_store.listed(session_id, **scope)
    profile = persona_store.persona(session_id, **scope)
    if not records and profile is None:
        return ""
    blocks: list[str] = []
    if profile is not None:
        blocks.append(_render_block("user-persona", profile.content.splitlines(), budget))
    else:
        persona_atoms = _ordered_kind(records, "persona")
        if persona_atoms:
            blocks.append(
                _render_block("memory-profile", [f"- [{atom.kind}] {atom.content}" for atom in persona_atoms], budget)
            )
    scene_records = scene_store.scenes(session_id, **scope)
    if scene_records:
        blocks.append(_render_block("memory-scenes", [_scene_navigation_line(record) for record in scene_records], budget))
    elif records:
        names = sorted({record.scene_name for record in records})
        blocks.append(_render_block("memory-scenes", [f"Scenes: {', '.join(names)}"], budget))
    activity = format_activity_range([stamp for atom in records for stamp in atom.timestamps])
    if activity:
        blocks.append(_render_block("memory-activity", [f"- Activity: {activity}"], budget))
    instructions = _ordered_kind(records, "instruction")
    if instructions:
        blocks.append(
            _render_block("memory-instructions", [f"- [{atom.kind}] {atom.content}" for atom in instructions], budget)
        )
    return "\n\n".join(block for block in blocks if block)


def assemble(
    session_id: str,
    user_message: str,
    top_k: int = 5,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> tuple[str, str]:
    budget = DEFAULT_CONTEXT_BUDGET
    scope = {"store": store, "team_id": team_id, "agent_id": agent_id, "user_id": user_id}
    prepend = prepend_context(session_id, user_message, top_k=top_k, budget=budget, **scope)
    stable = system_context(session_id, budget=budget, **scope)
    parts = [part for part in (stable, _GUIDANCE if stable or prepend else "") if part]
    system = _fit("\n\n".join(parts), budget.max_total_chars)
    return prepend, system


def format_activity_range(timestamps: Sequence[str]) -> str:
    moments = sorted(datetime.fromisoformat(stamp) for stamp in timestamps if stamp)
    if not moments:
        return ""
    return f"{_utc_minute(moments[0])} → {_utc_minute(moments[-1])}"


def _utc_minute(moment: datetime) -> str:
    return moment.astimezone(UTC).strftime("%Y-%m-%dT%H:%MZ")


def _ordered_kind(records: list[MemoryAtom], kind: str) -> list[MemoryAtom]:
    return sorted(
        (record for record in records if record.kind == kind),
        key=lambda record: (-record.priority, record.atom_id),
    )


def _scene_navigation_line(record: SceneRecord) -> str:
    heat = len(record.atom_versions)
    return (
        f"- {SCENE_URI_PREFIX}{record.path} (heat: {heat} atoms, priority {record.priority},"
        f" updated {record.updated_at.date().isoformat()}) — {record.summary}"
    )


def _line(document: MemoryEntry | MemoryAtom) -> str:
    if isinstance(document, MemoryAtom):
        moment = document.timestamps[-1][:10] if document.timestamps else ""
        suffix = f" (at: {moment})" if moment else ""
        return f"- [{document.kind}|{document.scene_name}] {document.content}{suffix}"
    return f"- {document.message}"


def _render_block(tag: str, lines: list[str], budget: ContextBudget) -> str:
    header = f"<{tag}>"
    footer = f"</{tag}>"
    kept: list[str] = []
    for line in lines:
        clipped = _fit(line, budget.max_chars_per_memory)
        proposal = "\n".join([header, *kept, clipped, footer])
        if len(proposal) > budget.max_total_chars:
            room = budget.max_total_chars - len("\n".join([header, *kept, footer])) - 2
            if room > len(TRUNCATION_MARKER):
                kept.append(_fit(clipped, room))
            break
        kept.append(clipped)
    if not kept:
        return ""
    return "\n".join([header, *kept, footer])


def _fit(text: str, limit: int) -> str:
    if limit <= 0:
        return ""
    if len(text) <= limit:
        return text
    if limit <= len(TRUNCATION_MARKER):
        return TRUNCATION_MARKER[:limit]
    return text[: limit - len(TRUNCATION_MARKER)].rstrip() + TRUNCATION_MARKER
