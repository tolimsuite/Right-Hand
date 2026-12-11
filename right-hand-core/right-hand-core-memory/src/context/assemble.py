"""Two-channel context assembly: volatile user-turn hits and cache-stable system memory."""

from dataclasses import dataclass

from retrieval.hybrid import search
from write import atoms as atom_store
from write.atoms import MemoryAtom
from write.store import MemoryEntry

TRUNCATION_MARKER = "…[truncated]"
_STABLE_KINDS = ("persona", "instruction")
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
    if not records:
        return ""
    profile = sorted(
        (record for record in records if record.kind in _STABLE_KINDS),
        key=lambda record: (-record.priority, record.atom_id),
    )
    scenes = sorted({record.scene_name for record in records})
    blocks: list[str] = []
    if profile:
        blocks.append(
            _render_block("memory-profile", [f"- [{record.kind}] {record.content}" for record in profile], budget)
        )
    if scenes:
        blocks.append(_render_block("memory-scenes", [f"Scenes: {', '.join(scenes)}"], budget))
    return "\n\n".join(block for block in blocks if block)


def assemble(session_id: str, user_message: str, top_k: int = 5) -> tuple[str, str]:
    budget = DEFAULT_CONTEXT_BUDGET
    prepend = prepend_context(session_id, user_message, top_k=top_k, budget=budget)
    stable = system_context(session_id, budget=budget)
    parts = [part for part in (stable, _GUIDANCE if stable or prepend else "") if part]
    system = _fit("\n\n".join(parts), budget.max_total_chars)
    return prepend, system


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
