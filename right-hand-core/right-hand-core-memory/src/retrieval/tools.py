"""Agent-facing recall tools: L1 atom search and L2 scene search sharing one per-turn budget."""

import math
from collections import Counter

from retrieval.budget import TurnSearchBudget
from retrieval.hybrid import DEFAULT_MIN_SCORE, SearchHit, search
from write import lexicon
from write import scenes as scene_store
from write.scenes import SceneRecord

SCENE_SEARCH_TOP_K = 3
_BM25_K1 = 1.2
_BM25_B = 0.75

SceneHit = tuple[SceneRecord, float]


def search_atoms(
    session_id: str,
    query: str,
    top_k: int = 5,
    *,
    min_score: float = DEFAULT_MIN_SCORE,
    char_budget: int | None = None,
    budget: TurnSearchBudget | None = None,
) -> list[SearchHit]:
    return search(
        session_id,
        query,
        top_k=top_k,
        min_score=min_score,
        char_budget=char_budget,
        budget=budget,
    )


def search_scenes(
    session_id: str,
    query: str,
    top_k: int = SCENE_SEARCH_TOP_K,
    *,
    budget: TurnSearchBudget | None = None,
) -> list[SceneHit]:
    if top_k <= 0:
        return []
    if budget is not None and not budget.spend():
        return []
    query_terms = lexicon.content_terms(query)
    if not query_terms:
        return []
    records = scene_store.scenes(session_id)
    if not records:
        return []
    token_lists = [_scene_tokens(record) for record in records]
    total = len(token_lists)
    average_length = sum(len(tokens) for tokens in token_lists) / total or 1.0
    document_frequency: Counter[str] = Counter()
    for tokens in token_lists:
        document_frequency.update(set(tokens))
    ranked: list[tuple[float, int, SceneRecord]] = []
    for index, (record, tokens) in enumerate(zip(records, token_lists)):
        frequencies = Counter(tokens)
        score = 0.0
        for term in query_terms:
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
                / (frequency + _BM25_K1 * (1 - _BM25_B + _BM25_B * len(tokens) / average_length))
            )
        if score > 0.0:
            ranked.append((score, index, record))
    ranked.sort(key=lambda item: (-item[0], item[1]))
    return [(record, score) for score, _index, record in ranked[:top_k]]


def _scene_tokens(record: SceneRecord) -> list[str]:
    return lexicon.content_tokens(f"{record.scene_name} {record.summary}")
