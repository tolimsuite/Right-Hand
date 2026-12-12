"""Fused recall across a session's memory records and the workspace knowledge base with source citations."""

from __future__ import annotations

import time
from collections.abc import Sequence
from dataclasses import dataclass, replace
from typing import TYPE_CHECKING, Literal

from knowledge import service as knowledge_service
from knowledge.search import KnowledgeHit
from retrieval.embedder import Embedder
from retrieval.hybrid import DEFAULT_MIN_SCORE, RRF_K, RecallStrategy, search
from write.atoms import MemoryAtom
from write.store import MemoryEntry

if TYPE_CHECKING:
    from write.persistence import MemoryStore

CitationSource = Literal["memory", "knowledge"]
KNOWLEDGE_KIND_LABEL = "page"
MAX_CITATION_CHARS = 400
_TRUNCATION_MARKER = "…"


@dataclass(frozen=True, slots=True)
class RecallCitation:
    source: CitationSource
    identifier: str
    reference: str
    text: str
    score: float
    kind: str
    session_id: str = ""
    title: str = ""
    revision: int = 0


def recall_with_knowledge(
    session_ids: Sequence[str],
    query: str,
    top_k: int = 5,
    *,
    min_score: float = DEFAULT_MIN_SCORE,
    strategy: RecallStrategy | str = RecallStrategy.HYBRID,
    embedder: Embedder | None = None,
    include_knowledge: bool = True,
    timeout_seconds: float | None = None,
    clock=time.monotonic,
    store: MemoryStore,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[RecallCitation]:
    if top_k <= 0:
        return []
    rankings: list[list[RecallCitation]] = []
    memory_citations: list[RecallCitation] = []
    for session_id in session_ids:
        hits = search(
            session_id,
            query,
            top_k=top_k,
            min_score=min_score,
            strategy=strategy,
            embedder=embedder,
            timeout_seconds=timeout_seconds,
            clock=clock,
            store=store,
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )
        memory_citations.extend(_memory_citation(session_id, document, score) for document, score in hits)
    memory_citations.sort(key=lambda citation: (-citation.score, citation.reference))
    if memory_citations:
        rankings.append(memory_citations)
    if include_knowledge:
        knowledge_hits = knowledge_service.search(
            store,
            query,
            top_k=top_k,
            min_score=min_score,
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )
        if knowledge_hits:
            rankings.append([_knowledge_citation(hit) for hit in knowledge_hits])
    return fuse_citations(rankings, limit=top_k)


def fuse_citations(
    rankings: Sequence[Sequence[RecallCitation]],
    *,
    k: int = RRF_K,
    limit: int | None = None,
) -> list[RecallCitation]:
    fused: dict[str, float] = {}
    selected: dict[str, RecallCitation] = {}
    relevance: dict[str, float] = {}
    for ranking in rankings:
        for rank, citation in enumerate(ranking):
            key = citation.reference
            if key not in selected or citation.score > relevance[key]:
                selected[key] = citation
            relevance[key] = max(relevance.get(key, citation.score), citation.score)
            fused[key] = fused.get(key, 0.0) + 1.0 / (k + rank + 1)
    ordered = sorted(fused, key=lambda key: (-fused[key], -relevance[key], key))
    citations = [replace(selected[key], score=fused[key]) for key in ordered]
    return citations if limit is None else citations[:limit]


def _memory_citation(session_id: str, document: MemoryEntry | MemoryAtom, score: float) -> RecallCitation:
    if isinstance(document, MemoryAtom):
        return RecallCitation(
            source="memory",
            identifier=document.atom_id,
            reference=f"memory://atoms/{document.atom_id}",
            text=_clip(document.content),
            score=score,
            kind=document.kind,
            session_id=session_id,
            revision=document.version,
        )
    return RecallCitation(
        source="memory",
        identifier=document.message_id,
        reference=f"memory://messages/{document.message_id}",
        text=_clip(document.message),
        score=score,
        kind="message",
        session_id=session_id,
    )


def _knowledge_citation(hit: KnowledgeHit) -> RecallCitation:
    page = hit.page
    return RecallCitation(
        source="knowledge",
        identifier=page.path,
        reference=f"knowledge://pages/{page.path}",
        text=_clip(f"{page.title}: {page.content}"),
        score=hit.score,
        kind=KNOWLEDGE_KIND_LABEL,
        title=page.title,
        revision=page.revision,
    )


def _clip(text: str) -> str:
    collapsed = " ".join(text.split())
    if len(collapsed) <= MAX_CITATION_CHARS:
        return collapsed
    return collapsed[: MAX_CITATION_CHARS - 1].rstrip() + _TRUNCATION_MARKER
