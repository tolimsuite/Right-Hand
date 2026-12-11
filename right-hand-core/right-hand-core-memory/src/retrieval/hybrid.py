"""Keyword and vector recall over L1 atoms fused with reciprocal rank fusion, with strategy and budget guards."""

from __future__ import annotations

import math
import time
from collections import Counter
from collections.abc import Sequence
from enum import Enum
from typing import TYPE_CHECKING

from retrieval.budget import TurnSearchBudget
from retrieval.embedder import Embedder, MemoryRecallError
from write import atoms as atom_store
from write import lexicon
from write.atoms import MemoryAtom
from write.store import MemoryEntry, recent

if TYPE_CHECKING:
    from write.persistence import MemoryStore

RRF_K = 60
DEFAULT_TOP_K = 5
DEFAULT_MIN_SCORE = 0.3
DEFAULT_MAX_CANDIDATES = 1000
_CANDIDATE_FACTOR = 3
_BM25_K1 = 1.2
_BM25_B = 0.75

SearchHit = tuple[MemoryEntry | MemoryAtom, float]


class RecallStrategy(str, Enum):
    HYBRID = "hybrid"
    BM25 = "bm25"
    VECTOR = "vector"


def search(
    session_id: str,
    query: str,
    top_k: int = DEFAULT_TOP_K,
    min_score: float = DEFAULT_MIN_SCORE,
    *,
    char_budget: int | None = None,
    budget: TurnSearchBudget | None = None,
    strategy: RecallStrategy | str = RecallStrategy.HYBRID,
    embedder: Embedder | None = None,
    timeout_seconds: float | None = None,
    max_candidates: int = DEFAULT_MAX_CANDIDATES,
    clock=time.monotonic,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[SearchHit]:
    if top_k <= 0:
        return []
    if max_candidates < 1:
        raise ValueError(f"max_candidates must be at least 1: {max_candidates}")
    if timeout_seconds is not None and timeout_seconds <= 0:
        raise ValueError(f"timeout_seconds must be positive: {timeout_seconds}")
    mode = RecallStrategy(strategy)
    # An exhausted turn budget returns no hits without spending more attempts.
    if budget is not None and not budget.spend():
        return []
    deadline = None if timeout_seconds is None else clock() + timeout_seconds
    query_terms = lexicon.content_terms(query)
    if not query_terms and (embedder is None or mode is RecallStrategy.BM25):
        return []
    documents = _documents(session_id, store, team_id, agent_id, user_id)[:max_candidates]
    if not documents:
        return []
    keyword: list[SearchHit] = []
    if mode is not RecallStrategy.VECTOR and query_terms:
        keyword = [hit for hit in _keyword_ranking(documents, query_terms) if hit[1] >= min_score]
    _enforce_deadline(deadline, clock)
    vector: list[SearchHit] = []
    if mode is not RecallStrategy.BM25:
        ranking = (
            _embedding_ranking(documents, query, embedder)
            if embedder is not None
            else _hashed_vector_ranking(documents, query)
        )
        vector = [hit for hit in ranking if hit[1] >= min_score]
    _enforce_deadline(deadline, clock)
    depth = top_k * _CANDIDATE_FACTOR
    rankings = [ranking[:depth] for ranking in (keyword, vector) if ranking]
    if not rankings:
        return []
    fused = fuse_rankings(rankings)
    if char_budget is not None and char_budget > 0:
        fused = _apply_char_budget(fused, char_budget)
    return fused[:top_k]


def fuse_rankings(
    rankings: Sequence[Sequence[SearchHit]],
    *,
    k: int = RRF_K,
) -> list[SearchHit]:
    fused: dict[str, float] = {}
    relevance: dict[str, float] = {}
    documents: dict[str, MemoryEntry | MemoryAtom] = {}
    for ranking in rankings:
        for rank, (document, score) in enumerate(ranking):
            key = _document_key(document)
            documents[key] = document
            fused[key] = fused.get(key, 0.0) + 1.0 / (k + rank + 1)
            relevance[key] = max(relevance.get(key, score), score)
    ordered = sorted(fused, key=lambda key: (-fused[key], -relevance[key], key))
    return [(documents[key], relevance[key]) for key in ordered]


def _documents(
    session_id: str,
    store: MemoryStore | None,
    team_id: str,
    agent_id: str,
    user_id: str,
) -> list[MemoryEntry | MemoryAtom]:
    # Atoms are the retrieval layer; L0 is scanned only until the first consolidation.
    if atom_store.count(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id) > 0:
        return atom_store.listed(session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id)
    return recent(
        session_id,
        DEFAULT_MAX_CANDIDATES,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )


def _document_key(document: MemoryEntry | MemoryAtom) -> str:
    return document.atom_id if isinstance(document, MemoryAtom) else document.message_id


def _enforce_deadline(deadline: float | None, clock) -> None:
    if deadline is not None and clock() > deadline:
        raise MemoryRecallError("recall deadline exceeded before the result was complete")


def _keyword_ranking(
    documents: Sequence[MemoryEntry | MemoryAtom],
    query_terms: set[str],
) -> list[SearchHit]:
    token_lists = [lexicon.content_tokens(lexicon.text_of(document)) for document in documents]
    total = len(token_lists)
    average_length = sum(len(tokens) for tokens in token_lists) / total or 1.0
    document_frequency: Counter[str] = Counter()
    for token_list in token_lists:
        document_frequency.update(set(token_list))
    ranked: list[tuple[float, float, int, MemoryEntry | MemoryAtom]] = []
    for index, (document, token_list) in enumerate(zip(documents, token_lists)):
        frequencies = Counter(token_list)
        bm25 = 0.0
        for term in query_terms:
            frequency = frequencies.get(term, 0)
            if frequency == 0:
                continue
            inverse_frequency = math.log(
                1 + (total - document_frequency[term] + 0.5) / (document_frequency[term] + 0.5)
            )
            bm25 += (
                inverse_frequency
                * frequency
                * (_BM25_K1 + 1)
                / (frequency + _BM25_K1 * (1 - _BM25_B + _BM25_B * len(token_list) / average_length))
            )
        if bm25 <= 0.0:
            continue
        coverage = len(query_terms & set(token_list)) / len(query_terms)
        ranked.append((bm25, coverage, index, document))
    ranked.sort(key=lambda item: (-item[0], -item[1], item[2]))
    return [(document, coverage) for _bm25, coverage, _index, document in ranked]


def _hashed_vector_ranking(
    documents: Sequence[MemoryEntry | MemoryAtom],
    query: str,
) -> list[SearchHit]:
    query_vector = lexicon.hashed_vector(query)
    ranked: list[tuple[float, int, MemoryEntry | MemoryAtom]] = []
    for index, document in enumerate(documents):
        similarity = lexicon.cosine(query_vector, lexicon.hashed_vector(lexicon.text_of(document)))
        if similarity > 0.0:
            ranked.append((similarity, index, document))
    ranked.sort(key=lambda item: (-item[0], item[1]))
    return [(document, similarity) for similarity, _index, document in ranked]


def _embedding_ranking(
    documents: Sequence[MemoryEntry | MemoryAtom],
    query: str,
    embedder: Embedder,
) -> list[SearchHit]:
    texts = [query, *(lexicon.text_of(document) for document in documents)]
    vectors = embedder(texts)
    if len(vectors) != len(texts):
        raise MemoryRecallError(f"embedding count mismatch: expected {len(texts)}, got {len(vectors)}")
    query_vector = vectors[0]
    if not query_vector:
        raise MemoryRecallError("embedding vector must not be empty")
    ranked: list[tuple[float, int, MemoryEntry | MemoryAtom]] = []
    for index, (document, vector) in enumerate(zip(documents, vectors[1:])):
        if len(vector) != len(query_vector):
            raise MemoryRecallError("embedding dimension mismatch across documents")
        similarity = lexicon.cosine(query_vector, vector)
        if similarity > 0.0:
            ranked.append((similarity, index, document))
    ranked.sort(key=lambda item: (-item[0], item[1]))
    return [(document, similarity) for similarity, _index, document in ranked]


def _apply_char_budget(hits: Sequence[SearchHit], char_budget: int) -> list[SearchHit]:
    kept: list[SearchHit] = []
    used = 0
    for hit in hits:
        length = len(lexicon.text_of(hit[0]))
        if kept and used + length > char_budget:
            break
        kept.append(hit)
        used += length
    return kept
