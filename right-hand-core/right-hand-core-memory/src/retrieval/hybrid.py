"""Hybrid keyword and hashed-vector recall over L1 atoms, fused with reciprocal rank fusion."""

import math
from collections import Counter
from collections.abc import Sequence

from retrieval.budget import TurnSearchBudget
from write import atoms as atom_store
from write import lexicon
from write.atoms import MemoryAtom
from write.store import MemoryEntry, recent

RRF_K = 60
DEFAULT_TOP_K = 5
DEFAULT_MIN_SCORE = 0.3
_SCAN_LIMIT = 1000
_CANDIDATE_FACTOR = 3
_BM25_K1 = 1.2
_BM25_B = 0.75

SearchHit = tuple[MemoryEntry | MemoryAtom, float]


def search(
    session_id: str,
    query: str,
    top_k: int = DEFAULT_TOP_K,
    min_score: float = DEFAULT_MIN_SCORE,
    *,
    char_budget: int | None = None,
    budget: TurnSearchBudget | None = None,
) -> list[SearchHit]:
    if top_k <= 0:
        return []
    # An exhausted turn budget returns no hits without spending more attempts.
    if budget is not None and not budget.spend():
        return []
    query_terms = lexicon.content_terms(query)
    if not query_terms:
        return []
    documents = _documents(session_id)
    if not documents:
        return []
    keyword = [
        hit for hit in _keyword_ranking(documents, query_terms) if hit[1] >= min_score
    ]
    vector = [hit for hit in _vector_ranking(documents, query) if hit[1] >= min_score]
    depth = top_k * _CANDIDATE_FACTOR
    fused = fuse_rankings([keyword[:depth], vector[:depth]])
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


def _documents(session_id: str) -> list[MemoryEntry | MemoryAtom]:
    # Atoms are the retrieval layer; L0 is scanned only until the first consolidation.
    if atom_store.count(session_id) > 0:
        return atom_store.listed(session_id)
    return recent(session_id, _SCAN_LIMIT)


def _document_key(document: MemoryEntry | MemoryAtom) -> str:
    return document.atom_id if isinstance(document, MemoryAtom) else document.message_id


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


def _vector_ranking(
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
