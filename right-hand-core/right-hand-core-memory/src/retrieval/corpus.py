"""Process-local recall corpora of L1 atoms or L0 messages, refreshed through the store revision counter."""

from __future__ import annotations

import threading
from collections import Counter
from collections.abc import Sequence
from dataclasses import dataclass, field
from typing import TYPE_CHECKING

from write import atoms as atom_store
from write import lexicon
from write.atoms import MemoryAtom
from write.store import MemoryEntry, recent

if TYPE_CHECKING:
    from write.persistence import MemoryStore

RecallDocument = MemoryEntry | MemoryAtom
_Scope = tuple[str, str, str, str]


@dataclass(frozen=True, slots=True)
class RecallCorpus:
    documents: tuple[RecallDocument, ...]
    term_frequencies: tuple[Counter[str], ...]
    term_sets: tuple[frozenset[str], ...]
    token_counts: tuple[int, ...]
    document_frequency: Counter[str]
    average_length: float
    hashed_vectors: tuple[tuple[float, ...], ...]

    def limited(self, limit: int) -> RecallCorpus:
        if limit >= len(self.documents):
            return self
        term_sets = self.term_sets[:limit]
        document_frequency: Counter[str] = Counter()
        for terms in term_sets:
            document_frequency.update(terms)
        token_counts = self.token_counts[:limit]
        return RecallCorpus(
            documents=self.documents[:limit],
            term_frequencies=self.term_frequencies[:limit],
            term_sets=term_sets,
            token_counts=token_counts,
            document_frequency=document_frequency,
            average_length=sum(token_counts) / limit or 1.0,
            hashed_vectors=self.hashed_vectors[:limit],
        )


@dataclass(slots=True)
class _ScopeEntry:
    revision: int
    corpus: RecallCorpus
    views: dict[int, RecallCorpus] = field(default_factory=dict)


class RecallCorpusCache:
    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._entries: dict[_Scope, _ScopeEntry] = {}

    def corpus(
        self,
        store: MemoryStore,
        session_id: str,
        *,
        max_candidates: int,
        message_limit: int,
        team_id: str,
        agent_id: str,
        user_id: str,
    ) -> RecallCorpus:
        scope = (session_id, team_id, agent_id, user_id)
        revision = store.recall_revision(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
        with self._lock:
            entry = self._entries.get(scope)
            if entry is not None and entry.revision == revision:
                cached = entry.views.get(max_candidates)
                if cached is not None:
                    return cached
                corpus = entry.corpus
            else:
                corpus = None
        if corpus is None:
            corpus = build_corpus(
                select_documents(
                    session_id,
                    store,
                    message_limit=message_limit,
                    team_id=team_id,
                    agent_id=agent_id,
                    user_id=user_id,
                )
            )
        view = corpus.limited(max_candidates)
        with self._lock:
            current = self._entries.get(scope)
            if current is None:
                current = _ScopeEntry(revision=revision, corpus=corpus)
                self._entries[scope] = current
            if current.revision == revision:
                current.views[max_candidates] = view
        return view

    def invalidate(self, session_id: str, *, team_id: str, agent_id: str, user_id: str) -> None:
        scope = (session_id, team_id, agent_id, user_id)
        with self._lock:
            self._entries.pop(scope, None)


def select_documents(
    session_id: str,
    store: MemoryStore | None,
    *,
    message_limit: int,
    team_id: str,
    agent_id: str,
    user_id: str,
) -> list[RecallDocument]:
    # Atoms are the retrieval layer; L0 is scanned only until the first consolidation.
    if atom_store.count(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id) > 0:
        return atom_store.listed(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return recent(session_id, message_limit, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)


def build_corpus(documents: Sequence[RecallDocument]) -> RecallCorpus:
    texts = [lexicon.text_of(document) for document in documents]
    token_lists = [lexicon.content_tokens(text) for text in texts]
    total = len(token_lists)
    term_sets = tuple(frozenset(tokens) for tokens in token_lists)
    document_frequency: Counter[str] = Counter()
    for terms in term_sets:
        document_frequency.update(terms)
    return RecallCorpus(
        documents=tuple(documents),
        term_frequencies=tuple(Counter(tokens) for tokens in token_lists),
        term_sets=term_sets,
        token_counts=tuple(len(tokens) for tokens in token_lists),
        document_frequency=document_frequency,
        average_length=(sum(len(tokens) for tokens in token_lists) / total or 1.0) if total else 1.0,
        hashed_vectors=tuple(tuple(lexicon.hashed_vector(text)) for text in texts),
    )
