"""Deterministic L1 atom extraction and store/update/merge/skip dedup decisions over the L0 log."""

from __future__ import annotations

import logging
import re
from collections.abc import Sequence
from dataclasses import dataclass, replace
from datetime import UTC, datetime
from typing import TYPE_CHECKING, Literal, Protocol

from write import atoms as atom_store
from write import lexicon
from write import store as message_log
from write.atoms import AtomKind, MemoryAtom
from write.extraction import AtomExtractor, ExtractedMemory, ExtractionError
from write.store import MemoryEntry

if TYPE_CHECKING:
    from write.persistence import MemoryStore

TURN_TRIGGER = 5
IDLE_SECONDS = 30
MIN_MESSAGE_CHARS = 12
MAX_ATOM_CHARS = 400

SKIP_SIMILARITY = 0.92
UPDATE_SIMILARITY = 0.72
MERGE_SIMILARITY = 0.45
MERGE_TARGET_LIMIT = 3
KIND_BONUS = 0.05
SCENE_BONUS = 0.03
PRIORITY_BOOST = 5

_logger = logging.getLogger(__name__)


_MIN_PRIORITY = {"persona": 50, "episodic": 60, "instruction": 70}
_HARD_INSTRUCTION = re.compile(
    r"\b(?:always|never|must|do not|don't|dont|no longer|under no circumstances)\b"
)
_PERSONA_IDENTITY = re.compile(
    r"\b(?:i am|i'm|my name|call me|i cannot|i can't|allergic|i live|i work as)\b"
)
_PERSONA_PREFERENCE = re.compile(
    r"\b(?:i like|i love|i prefer|i hate|i dislike|i enjoy|i want|i need|we like|we prefer|i usually)\b"
)
_SOFT_INSTRUCTION = re.compile(r"\b(?:make sure|remember|ensure|avoid|keep in mind|should)\b")
_EPISODIC = re.compile(
    r"\b(?:today|yesterday|tomorrow|last|next|decided|launched|shipped|completed|finished|"
    r"started|scheduled|meeting|plan to)\b"
)

_consumed: dict[str, set[str]] = {}


@dataclass(frozen=True, slots=True)
class DedupDecision:
    action: Literal["store", "update", "merge", "skip"]
    target_ids: tuple[str, ...] = ()
    content: str | None = None
    kind: AtomKind | None = None
    priority: int | None = None
    timestamps: tuple[str, ...] = ()
    degraded: bool = False


@dataclass(frozen=True, slots=True)
class ConsolidationResult:
    written: tuple[MemoryAtom, ...]
    decisions: tuple[DedupDecision, ...]


def extract_atoms(
    session_id: str,
    *,
    now: datetime | None = None,
    extractor: AtomExtractor | None = None,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[MemoryAtom]:
    written_at = datetime.now(UTC) if now is None else now
    scope = {"store": store, "team_id": team_id, "agent_id": agent_id, "user_id": user_id}
    pending = _pending(session_id, **scope)
    extracted = _extract_with(extractor, session_id, pending, written_at)
    if extracted is not None:
        return extracted
    return _extract_pending(session_id, pending, written_at)


def should_consolidate(
    session_id: str,
    *,
    now: datetime | None = None,
    every_n: int = TURN_TRIGGER,
    idle_seconds: float = IDLE_SECONDS,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> bool:
    if every_n < 1:
        raise ValueError(f"every_n must be at least 1: {every_n}")
    pending = _pending(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)
    if not pending:
        return False
    if len(pending) >= every_n:
        return True
    latest = max(entry.at for entry in pending)
    current = datetime.now(UTC) if now is None else now
    return (current - latest).total_seconds() >= idle_seconds


def dedupe(candidates: Sequence[MemoryAtom] | None, new_atom: MemoryAtom) -> DedupDecision:
    if candidates is None:
        return DedupDecision(action="store", degraded=True)
    new_terms = lexicon.content_terms(new_atom.content)
    if not new_terms:
        return DedupDecision(action="store", degraded=True)
    if not candidates:
        return DedupDecision(action="store")
    ranked = sorted(
        ((_score(candidate, new_atom), candidate) for candidate in candidates),
        key=lambda pair: (-pair[0], pair[1].atom_id),
    )
    best_score, best = ranked[0]
    best_terms = lexicon.content_terms(best.content)
    # A negation flip is a contradiction even when the token overlap score is high, so it must be judged first.
    if best_terms & new_terms and lexicon.contains_negation(best.content) != lexicon.contains_negation(
        new_atom.content
    ):
        return DedupDecision(action="store")
    new_only_terms = new_terms - best_terms
    # Only a new atom that adds no content term is redundant; a refinement must reach the update/merge branches.
    if not new_only_terms and best_score >= SKIP_SIMILARITY and best.priority >= new_atom.priority:
        return DedupDecision(action="skip", target_ids=(best.atom_id,))
    no_increment = (
        not new_only_terms
        and set(best.timestamps) >= set(new_atom.timestamps)
        and best.priority >= new_atom.priority
    )
    if no_increment:
        return DedupDecision(action="skip", target_ids=(best.atom_id,))
    refinement = bool(best_terms) and best_terms <= new_terms
    loses_detail = bool(best_terms - new_terms)
    newer = _latest_timestamp(new_atom.timestamps) >= _latest_timestamp(best.timestamps)
    merged_priority = min(100, max(best.priority, new_atom.priority) + PRIORITY_BOOST)
    merged_timestamps = _sorted_union(new_atom.timestamps, best.timestamps)
    supersedes = refinement or best_score >= SKIP_SIMILARITY or (
        best_score >= UPDATE_SIMILARITY and not loses_detail
    )
    if newer and supersedes:
        return DedupDecision(
            action="update",
            target_ids=(best.atom_id,),
            content=new_atom.content,
            kind=new_atom.kind,
            priority=merged_priority,
            timestamps=merged_timestamps,
        )
    if refinement and best_score >= MERGE_SIMILARITY:
        return DedupDecision(
            action="merge",
            target_ids=(best.atom_id,),
            content=new_atom.content,
            kind=new_atom.kind,
            priority=merged_priority,
            timestamps=merged_timestamps,
        )
    targets = [candidate for score, candidate in ranked if score >= MERGE_SIMILARITY][:MERGE_TARGET_LIMIT]
    complementary = [target for target in targets if lexicon.content_terms(target.content) - new_terms]
    if complementary:
        merged_priority = min(
            100,
            max([new_atom.priority, *(target.priority for target in complementary)]) + PRIORITY_BOOST,
        )
        return DedupDecision(
            action="merge",
            target_ids=tuple(target.atom_id for target in complementary),
            content=_merged_content(new_atom, complementary),
            kind=_merged_kind(new_atom, complementary),
            priority=merged_priority,
            timestamps=_sorted_union(new_atom.timestamps, *(target.timestamps for target in complementary)),
        )
    return DedupDecision(action="store")


class ConflictDecider(Protocol):
    def decide(
        self, candidates: Sequence[MemoryAtom] | None, new_atom: MemoryAtom
    ) -> DedupDecision: ...


class DefaultConflictDecider:
    def decide(
        self, candidates: Sequence[MemoryAtom] | None, new_atom: MemoryAtom
    ) -> DedupDecision:
        return dedupe(candidates, new_atom)


DEFAULT_CONFLICT_DECIDER = DefaultConflictDecider()


def recall_candidates(
    session_id: str,
    atom: MemoryAtom,
    *,
    top_k: int = 5,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[MemoryAtom]:
    session_atoms = [
        candidate
        for candidate in atom_store.listed(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)
        if candidate.atom_id != atom.atom_id
    ]
    scored = sorted(
        ((_score(candidate, atom), candidate) for candidate in session_atoms),
        key=lambda pair: (-pair[0], pair[1].atom_id),
    )
    return [candidate for score, candidate in scored[:top_k] if score > 0.0]


def apply_decision(
    session_id: str,
    new_atom: MemoryAtom,
    decision: DedupDecision,
    *,
    now: datetime | None = None,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> MemoryAtom | None:
    if decision.action == "skip":
        return None
    scope = {"store": store, "team_id": team_id, "agent_id": agent_id, "user_id": user_id}
    written_at = datetime.now(UTC) if now is None else now
    targets = [
        target
        for target in (atom_store.get(session_id, atom_id, **scope) for atom_id in decision.target_ids)
        if target
    ]
    if decision.action == "store" or not targets:
        stored = replace(new_atom, version=1, created_at=written_at, updated_at=written_at)
        atom_store.put(stored, **scope)
        return stored
    target_sources = [source for target in targets for source in target.source_message_ids]
    # Provenance and the timestamp trail survive a supersede; only the content and version move forward.
    source_ids = tuple(dict.fromkeys((*new_atom.source_message_ids, *target_sources)))
    timestamps = (
        decision.timestamps
        if decision.timestamps
        else _sorted_union(new_atom.timestamps, *(target.timestamps for target in targets))
    )
    updated = replace(
        new_atom,
        content=new_atom.content if decision.content is None else decision.content,
        kind=new_atom.kind if decision.kind is None else decision.kind,
        priority=new_atom.priority if decision.priority is None else decision.priority,
        timestamps=timestamps,
        source_message_ids=source_ids,
        version=max(target.version for target in targets) + 1,
        created_at=min(target.created_at for target in targets),
        updated_at=written_at,
    )
    atom_store.remove(session_id, decision.target_ids, **scope)
    atom_store.put(updated, **scope)
    return updated


def consolidate(
    session_id: str,
    *,
    top_k: int = 5,
    now: datetime | None = None,
    decider: ConflictDecider | None = None,
    extractor: AtomExtractor | None = None,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> ConsolidationResult:
    scope = {"store": store, "team_id": team_id, "agent_id": agent_id, "user_id": user_id}
    resolved_decider = DEFAULT_CONFLICT_DECIDER if decider is None else decider
    written: list[MemoryAtom] = []
    decisions: list[DedupDecision] = []
    pending = _pending(session_id, **scope)
    written_at = datetime.now(UTC) if now is None else now
    extracted = _extract_with(extractor, session_id, pending, written_at)
    if extracted is None:
        extracted = _extract_pending(session_id, pending, written_at)
    for new_atom in extracted:
        candidates = recall_candidates(session_id, new_atom, top_k=top_k, **scope)
        decision = resolved_decider.decide(candidates, new_atom)
        decisions.append(decision)
        stored = apply_decision(session_id, new_atom, decision, now=written_at, **scope)
        if stored is not None:
            written.append(stored)
    _consume(session_id, pending, **scope)
    return ConsolidationResult(written=tuple(written), decisions=tuple(decisions))


def _pending(
    session_id: str,
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[MemoryEntry]:
    if store is not None:
        return store.pending(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
    consumed = _consumed.get(session_id, set())
    return [entry for entry in message_log.messages(session_id) if entry.message_id not in consumed]


def _extract_pending(
    session_id: str, pending: Sequence[MemoryEntry], written_at: datetime
) -> list[MemoryAtom]:
    if not pending:
        return []
    scenes = _scene_names(pending)
    extracted: dict[str, MemoryAtom] = {}
    for entry in pending:
        content = _clip(entry.message)
        if len(content) < MIN_MESSAGE_CHARS:
            continue
        classified = _classify(content, entry.priority)
        if classified is None:
            continue
        kind, priority = classified
        key = content.lower()
        existing = extracted.get(key)
        if existing is not None:
            extracted[key] = replace(
                existing,
                priority=max(existing.priority, priority),
                source_message_ids=existing.source_message_ids + (entry.message_id,),
                timestamps=_sorted_union(existing.timestamps, (_iso(entry.at),)),
            )
            continue
        extracted[key] = MemoryAtom(
            atom_id=f"a-{entry.message_id}",
            session_id=session_id,
            kind=kind,
            content=content,
            priority=priority,
            scene_name=scenes[entry.message_id],
            source_message_ids=(entry.message_id,),
            timestamps=(_iso(entry.at),),
            version=1,
            created_at=written_at,
            updated_at=written_at,
        )
    return list(extracted.values())


def _extract_with(
    extractor: AtomExtractor | None,
    session_id: str,
    pending: Sequence[MemoryEntry],
    written_at: datetime,
) -> list[MemoryAtom] | None:
    if extractor is None or not pending:
        return None
    try:
        extracted = extractor.extract(pending)
    except ExtractionError as error:
        _logger.warning("llm extraction fell back to deterministic sessionId=%s reason=%s", session_id, error)
        return None
    if extracted is None:
        return None
    return _materialize(session_id, extracted, pending, written_at)


def _materialize(
    session_id: str,
    extracted: Sequence[ExtractedMemory],
    pending: Sequence[MemoryEntry],
    written_at: datetime,
) -> list[MemoryAtom]:
    entries = {entry.message_id: entry for entry in pending}
    atoms: dict[str, MemoryAtom] = {}
    used_ids: set[str] = set()
    for memory in extracted:
        content = _clip(memory.content)
        if not content:
            continue
        key = content.lower()
        if key in atoms:
            continue
        unknown = [message_id for message_id in memory.source_message_ids if message_id not in entries]
        if unknown:
            raise ValueError(f"extractor referenced unknown L0 messages: {unknown!r}")
        base_id = f"a-{memory.source_message_ids[0]}"
        atom_id = base_id
        suffix = 2
        while atom_id in used_ids:
            atom_id = f"{base_id}-{suffix}"
            suffix += 1
        used_ids.add(atom_id)
        stamp_groups = tuple((_iso(entries[message_id].at),) for message_id in memory.source_message_ids)
        atoms[key] = MemoryAtom(
            atom_id=atom_id,
            session_id=session_id,
            kind=memory.kind,
            content=content,
            priority=memory.priority,
            scene_name=memory.scene_name,
            source_message_ids=tuple(memory.source_message_ids),
            timestamps=_sorted_union(*stamp_groups),
            version=1,
            created_at=written_at,
            updated_at=written_at,
        )
    return list(atoms.values())


def _consume(
    session_id: str,
    pending: Sequence[MemoryEntry],
    *,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> None:
    if store is not None:
        store.mark_consumed(
            session_id,
            tuple(entry.message_id for entry in pending),
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )
        return
    consumed = _consumed.setdefault(session_id, set())
    consumed.update(entry.message_id for entry in pending)
    remaining = {entry.message_id for entry in message_log.messages(session_id)}
    _consumed[session_id] = consumed & remaining


def _classify(content: str, message_priority: int) -> tuple[AtomKind, int] | None:
    lowered = content.lower()
    if _HARD_INSTRUCTION.search(lowered):
        kind, base = ("instruction", 92)
    elif _PERSONA_IDENTITY.search(lowered):
        kind, base = ("persona", 82)
    elif _PERSONA_PREFERENCE.search(lowered):
        kind, base = ("persona", 66)
    elif _SOFT_INSTRUCTION.search(lowered):
        kind, base = ("instruction", 78)
    elif _EPISODIC.search(lowered):
        kind, base = ("episodic", 72)
    else:
        kind, base = ("episodic", 55)
    offset = max(-5, min(5, (message_priority - 50) // 10))
    priority = max(0, min(100, base + offset))
    if priority < _MIN_PRIORITY[kind]:
        return None
    return kind, priority


def _score(candidate: MemoryAtom, new_atom: MemoryAtom) -> float:
    base = lexicon.jaccard(
        lexicon.content_terms(candidate.content), lexicon.content_terms(new_atom.content)
    )
    if candidate.kind == new_atom.kind:
        base += KIND_BONUS
    if candidate.scene_name == new_atom.scene_name:
        base += SCENE_BONUS
    return min(base, 1.0)


def _merged_content(new_atom: MemoryAtom, targets: Sequence[MemoryAtom]) -> str:
    parts = [new_atom.content]
    for target in targets:
        if all(target.content.lower() not in part.lower() for part in parts):
            parts.append(target.content)
    return _clip("; ".join(parts))


def _merged_kind(new_atom: MemoryAtom, targets: Sequence[MemoryAtom]) -> AtomKind:
    if any(target.kind == new_atom.kind for target in targets):
        return new_atom.kind
    return max(targets, key=lambda target: (target.priority, target.atom_id)).kind


def _scene_names(entries: Sequence[MemoryEntry]) -> dict[str, str]:
    groups: list[list[MemoryEntry]] = []
    current: list[MemoryEntry] = []
    scene_terms: set[str] = set()
    for entry in entries:
        terms = lexicon.content_terms(entry.message)
        if len(current) >= 2 and terms and scene_terms and not (terms & scene_terms):
            groups.append(current)
            current = []
            scene_terms = set()
        current.append(entry)
        scene_terms |= terms
    if current:
        groups.append(current)
    names: dict[str, str] = {}
    for group in groups:
        name = _dominant_term(group)
        for entry in group:
            names[entry.message_id] = name
    return names


def _dominant_term(entries: Sequence[MemoryEntry]) -> str:
    counts: dict[str, int] = {}
    first_seen: dict[str, int] = {}
    for entry in entries:
        for term in lexicon.content_tokens(entry.message):
            counts[term] = counts.get(term, 0) + 1
            first_seen.setdefault(term, len(first_seen))
    if not counts:
        return "general"
    return min(counts, key=lambda term: (-counts[term], first_seen[term]))


def _clip(text: str) -> str:
    collapsed = " ".join(text.split())
    if len(collapsed) <= MAX_ATOM_CHARS:
        return collapsed
    return collapsed[: MAX_ATOM_CHARS - 1].rstrip() + "…"


def _iso(moment: datetime) -> str:
    return moment.astimezone(UTC).isoformat()


def _sorted_union(*timestamp_groups: Sequence[str]) -> tuple[str, ...]:
    return tuple(sorted({stamp for group in timestamp_groups for stamp in group}))


def _latest_timestamp(timestamps: Sequence[str]) -> str:
    return max(timestamps) if timestamps else ""
