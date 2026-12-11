"""Two-channel context assembly: volatile user-turn hits and cache-stable system memory."""

from dataclasses import dataclass

from retrieval.hybrid import search
from write import atoms as atom_store
from write import persona as persona_store
from write import scenes as scene_store
from write.atoms import MemoryAtom
from write.scenes import SceneRecord
from write.store import MemoryEntry

TRUNCATION_MARKER = "…[truncated]"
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
) -> str:
    hits = search(session_id, user_message, top_k=top_k)
    if not hits:
        return ""
    return _render_block("recalled-memory", [_line(document) for document, _score in hits], budget)


def system_context(
    session_id: str,
    *,
    budget: ContextBudget = DEFAULT_CONTEXT_BUDGET,
) -> str:
    records = atom_store.listed(session_id)
    profile = persona_store.persona(session_id)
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
    scene_records = scene_store.scenes(session_id)
    if scene_records:
        blocks.append(_render_block("memory-scenes", [_scene_navigation_line(record) for record in scene_records], budget))
    elif records:
        names = sorted({record.scene_name for record in records})
        blocks.append(_render_block("memory-scenes", [f"Scenes: {', '.join(names)}"], budget))
    instructions = _ordered_kind(records, "instruction")
    if instructions:
        blocks.append(
            _render_block("memory-instructions", [f"- [{atom.kind}] {atom.content}" for atom in instructions], budget)
        )
    return "\n\n".join(block for block in blocks if block)


def assemble(session_id: str, user_message: str, top_k: int = 5) -> tuple[str, str]:
    budget = DEFAULT_CONTEXT_BUDGET
    prepend = prepend_context(session_id, user_message, top_k=top_k, budget=budget)
    stable = system_context(session_id, budget=budget)
    parts = [part for part in (stable, _GUIDANCE if stable or prepend else "") if part]
    system = _fit("\n\n".join(parts), budget.max_total_chars)
    return prepend, system


def _ordered_kind(records: list[MemoryAtom], kind: str) -> list[MemoryAtom]:
    return sorted(
        (record for record in records if record.kind == kind),
        key=lambda record: (-record.priority, record.atom_id),
    )


def _scene_navigation_line(record: SceneRecord) -> str:
    return (
        f"- {record.path} (priority {record.priority}, updated {record.updated_at.date().isoformat()})"
        f" — {record.summary}"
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
