"""BM25 ranking over knowledge page titles and content within one isolation scope."""

from __future__ import annotations

import math
from collections import Counter
from collections.abc import Sequence
from dataclasses import dataclass

from knowledge.pages import KnowledgePage
from write import lexicon

DEFAULT_TOP_K = 5
DEFAULT_MIN_SCORE = 0.3
_BM25_K1 = 1.2
_BM25_B = 0.75


@dataclass(frozen=True, slots=True)
class KnowledgeHit:
    page: KnowledgePage
    score: float


def rank(
    pages: Sequence[KnowledgePage],
    query: str,
    top_k: int = DEFAULT_TOP_K,
    min_score: float = DEFAULT_MIN_SCORE,
) -> list[KnowledgeHit]:
    if top_k <= 0:
        return []
    if not 0.0 <= min_score <= 1.0:
        raise ValueError(f"min_score must be between 0.0 and 1.0: {min_score}")
    terms = lexicon.content_terms(query)
    if not terms or not pages:
        return []
    token_lists = [lexicon.content_tokens(_searchable_text(page)) for page in pages]
    total = len(token_lists)
    average_length = sum(len(tokens) for tokens in token_lists) / total or 1.0
    document_frequency: Counter[str] = Counter()
    for token_list in token_lists:
        document_frequency.update(set(token_list))
    ranked: list[tuple[float, float, str, KnowledgePage]] = []
    for page, token_list in zip(pages, token_lists):
        bm25 = _bm25(token_list, terms, document_frequency, total, average_length)
        if bm25 <= 0.0:
            continue
        coverage = len(terms & set(token_list)) / len(terms)
        if coverage < min_score:
            continue
        ranked.append((bm25, coverage, page.path, page))
    ranked.sort(key=lambda item: (-item[0], -item[1], item[2]))
    return [KnowledgeHit(page=page, score=coverage) for _bm25, coverage, _path, page in ranked[:top_k]]


def _searchable_text(page: KnowledgePage) -> str:
    return f"{page.title}\n{page.content}"


def _bm25(
    token_list: Sequence[str],
    terms: set[str],
    document_frequency: Counter[str],
    total: int,
    average_length: float,
) -> float:
    frequencies = Counter(token_list)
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
            / (frequency + _BM25_K1 * (1 - _BM25_B + _BM25_B * len(token_list) / average_length))
        )
    return score
