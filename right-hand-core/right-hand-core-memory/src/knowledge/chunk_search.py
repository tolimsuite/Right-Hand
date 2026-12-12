"""Chunk-level hybrid retrieval over knowledge chunks, fusing BM25 and vector ranks with RRF."""

from __future__ import annotations

import logging
import math
from collections import Counter
from collections.abc import Sequence
from dataclasses import dataclass

from knowledge.chunks import KnowledgeChunk
from knowledge.search import DEFAULT_MIN_SCORE, DEFAULT_TOP_K
from retrieval.embedder import Embedder, MemoryRecallError
from write import lexicon

_logger = logging.getLogger(__name__)

RRF_K = 60
_CANDIDATE_FACTOR = 3
_BM25_K1 = 1.2
_BM25_B = 0.75


@dataclass(frozen=True, slots=True)
class ChunkHit:
    chunk: KnowledgeChunk
    score: float


@dataclass(frozen=True, slots=True)
class ChunkCorpus:
    chunks: tuple[KnowledgeChunk, ...]
    term_frequencies: tuple[Counter[str], ...]
    term_sets: tuple[frozenset[str], ...]
    token_counts: tuple[int, ...]
    document_frequency: Counter[str]
    average_length: float


def build_chunk_corpus(chunks: Sequence[KnowledgeChunk]) -> ChunkCorpus:
    token_lists = [lexicon.content_tokens(_searchable_text(chunk)) for chunk in chunks]
    total = len(token_lists)
    average_length = (sum(len(tokens) for tokens in token_lists) / total) if total else 1.0
    term_sets = tuple(frozenset(tokens) for tokens in token_lists)
    document_frequency: Counter[str] = Counter()
    for terms in term_sets:
        document_frequency.update(terms)
    return ChunkCorpus(
        chunks=tuple(chunks),
        term_frequencies=tuple(Counter(tokens) for tokens in token_lists),
        term_sets=term_sets,
        token_counts=tuple(len(tokens) for tokens in token_lists),
        document_frequency=document_frequency,
        average_length=average_length or 1.0,
    )


def rank_chunks(
    corpus: ChunkCorpus,
    query: str,
    top_k: int = DEFAULT_TOP_K,
    min_score: float = DEFAULT_MIN_SCORE,
    *,
    embedder: Embedder | None = None,
) -> list[ChunkHit]:
    if top_k <= 0:
        return []
    if not 0.0 <= min_score <= 1.0:
        raise ValueError(f"min_score must be between 0.0 and 1.0: {min_score}")
    rankings: list[list[ChunkHit]] = []
    query_terms = lexicon.content_terms(query)
    if query_terms and corpus.chunks:
        keyword = [hit for hit in _keyword_ranking(corpus, query_terms) if hit.score >= min_score]
        if keyword:
            rankings.append(keyword)
    if embedder is not None and corpus.chunks:
        vector = [hit for hit in _vector_ranking(corpus, query, embedder) if hit.score >= min_score]
        if vector:
            rankings.append(vector)
    if not rankings:
        return []
    depth = top_k * _CANDIDATE_FACTOR
    return _fuse([ranking[:depth] for ranking in rankings])[:top_k]


def _searchable_text(chunk: KnowledgeChunk) -> str:
    return f"{chunk.title}\n{chunk.content}"


def _keyword_ranking(corpus: ChunkCorpus, query_terms: set[str]) -> list[ChunkHit]:
    total = len(corpus.chunks)
    ranked: list[tuple[float, float, str, KnowledgeChunk]] = []
    for chunk, frequencies, term_set, token_count in zip(
        corpus.chunks, corpus.term_frequencies, corpus.term_sets, corpus.token_counts
    ):
        bm25 = _bm25(frequencies, token_count, query_terms, corpus.document_frequency, total, corpus.average_length)
        if bm25 <= 0.0:
            continue
        coverage = len(query_terms & term_set) / len(query_terms)
        ranked.append((bm25, coverage, chunk.chunk_id, chunk))
    ranked.sort(key=lambda item: (-item[0], -item[1], item[2]))
    return [ChunkHit(chunk=chunk, score=coverage) for _bm25, coverage, _key, chunk in ranked]


def _vector_ranking(corpus: ChunkCorpus, query: str, embedder: Embedder) -> list[ChunkHit]:
    embedded = [(chunk, chunk.vector) for chunk in corpus.chunks if chunk.vector]
    if not embedded:
        return []
    try:
        query_vector = embedder([query])[0]
    except MemoryRecallError as error:
        _logger.warning("knowledge vector ranking degraded to bm25 error=%s", error)
        return []
    if not query_vector:
        _logger.warning("knowledge vector ranking degraded to bm25 reason=empty_query_vector")
        return []
    ranked: list[tuple[float, int, KnowledgeChunk]] = []
    for position, (chunk, vector) in enumerate(embedded):
        if len(vector) != len(query_vector):
            _logger.warning(
                "knowledge vector ranking degraded to bm25 reason=dimension_mismatch path=%s", chunk.path
            )
            return []
        similarity = lexicon.cosine(query_vector, vector)
        if similarity > 0.0:
            ranked.append((similarity, position, chunk))
    ranked.sort(key=lambda item: (-item[0], item[1]))
    return [ChunkHit(chunk=chunk, score=similarity) for similarity, _position, chunk in ranked]


def _fuse(rankings: Sequence[Sequence[ChunkHit]], *, k: int = RRF_K) -> list[ChunkHit]:
    fused: dict[str, float] = {}
    relevance: dict[str, float] = {}
    chunks: dict[str, KnowledgeChunk] = {}
    for ranking in rankings:
        for rank, hit in enumerate(ranking):
            key = hit.chunk.chunk_id
            chunks[key] = hit.chunk
            fused[key] = fused.get(key, 0.0) + 1.0 / (k + rank + 1)
            relevance[key] = max(relevance.get(key, hit.score), hit.score)
    ordered = sorted(fused, key=lambda key: (-fused[key], -relevance[key], key))
    return [ChunkHit(chunk=chunks[key], score=relevance[key]) for key in ordered]


def _bm25(
    frequencies: Counter[str],
    token_count: int,
    terms: set[str],
    document_frequency: Counter[str],
    total: int,
    average_length: float,
) -> float:
    score = 0.0
    for term in terms:
        frequency = frequencies.get(term, 0)
        if frequency == 0:
            continue
        inverse_frequency = math.log(
            1 + (total - document_frequency[term] + 0.5) / (document_frequency[term] + 0.5)
        )
        score += (
            inverse_frequency
            * frequency
            * (_BM25_K1 + 1)
            / (frequency + _BM25_K1 * (1 - _BM25_B + _BM25_B * token_count / average_length))
        )
    return score
