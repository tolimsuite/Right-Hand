"""Process-local corpora of knowledge pages and chunks, refreshed through the store revision counter."""

from __future__ import annotations

import threading
from typing import TYPE_CHECKING

from knowledge.chunk_search import ChunkCorpus, build_chunk_corpus
from knowledge.search import KnowledgeCorpus, build_corpus

if TYPE_CHECKING:
    from write.persistence import MemoryStore

_Scope = tuple[str, str, str]


class KnowledgeCorpusCache:
    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._revisions: dict[_Scope, int] = {}
        self._corpora: dict[_Scope, KnowledgeCorpus] = {}
        self._chunk_corpora: dict[_Scope, ChunkCorpus] = {}

    def corpus(
        self,
        store: MemoryStore,
        *,
        team_id: str,
        agent_id: str,
        user_id: str,
    ) -> KnowledgeCorpus:
        scope = (team_id, agent_id, user_id)
        revision = store.knowledge_revision()
        with self._lock:
            cached = self._corpora.get(scope)
            if cached is not None and self._revisions.get(scope) == revision:
                return cached
        corpus = build_corpus(store.knowledge_pages(team_id=team_id, agent_id=agent_id, user_id=user_id))
        with self._lock:
            self._corpora[scope] = corpus
            self._revisions[scope] = revision
        return corpus

    def chunk_corpus(
        self,
        store: MemoryStore,
        *,
        team_id: str,
        agent_id: str,
        user_id: str,
    ) -> ChunkCorpus:
        scope = (team_id, agent_id, user_id)
        revision = store.knowledge_revision()
        with self._lock:
            cached = self._chunk_corpora.get(scope)
            if cached is not None and self._revisions.get(scope) == revision:
                return cached
        corpus = build_chunk_corpus(
            store.knowledge_chunks(team_id=team_id, agent_id=agent_id, user_id=user_id)
        )
        with self._lock:
            self._chunk_corpora[scope] = corpus
            self._revisions[scope] = revision
        return corpus

    def invalidate(self, *, team_id: str, agent_id: str, user_id: str) -> None:
        scope = (team_id, agent_id, user_id)
        with self._lock:
            self._corpora.pop(scope, None)
            self._chunk_corpora.pop(scope, None)
            self._revisions.pop(scope, None)
