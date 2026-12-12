"""Knowledge base use cases: ingest documents, read and list pages, follow links, and search."""

from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime

from knowledge.errors import KnowledgePageNotFoundError
from knowledge.pages import KnowledgePage, derive_title, extract_links, normalize_path
from knowledge.search import DEFAULT_MIN_SCORE, DEFAULT_TOP_K, KnowledgeHit, rank_corpus
from write.persistence import MemoryStore

DEFAULT_PAGE_SIZE = 20
MAX_PAGE_SIZE = 100


@dataclass(frozen=True, slots=True)
class PageSlice:
    items: tuple[KnowledgePage, ...]
    page: int
    size: int
    total: int


@dataclass(frozen=True, slots=True)
class KnowledgeLinks:
    path: str
    outbound: tuple[str, ...]
    inbound: tuple[str, ...]


def ingest(
    store: MemoryStore,
    path: str,
    content: str,
    title: str | None = None,
    *,
    now: datetime | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> KnowledgePage:
    normalized = normalize_path(path)
    resolved_title = derive_title(content, normalized) if title is None else _require_title(title)
    return store.save_knowledge_page(
        normalized,
        resolved_title,
        content,
        extract_links(content),
        now=now,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )


def page(
    store: MemoryStore,
    path: str,
    *,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> KnowledgePage:
    normalized = normalize_path(path)
    record = store.knowledge_page(normalized, team_id=team_id, agent_id=agent_id, user_id=user_id)
    if record is None:
        raise KnowledgePageNotFoundError(normalized)
    return record


def list_pages(
    store: MemoryStore,
    page_number: int = 1,
    size: int = DEFAULT_PAGE_SIZE,
    *,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> PageSlice:
    if page_number < 1:
        raise ValueError(f"page number must be at least 1: {page_number}")
    if not 1 <= size <= MAX_PAGE_SIZE:
        raise ValueError(f"page size must be between 1 and {MAX_PAGE_SIZE}: {size}")
    records = store.knowledge_pages(team_id=team_id, agent_id=agent_id, user_id=user_id)
    start = (page_number - 1) * size
    return PageSlice(
        items=tuple(records[start:start + size]),
        page=page_number,
        size=size,
        total=len(records),
    )


def links(
    store: MemoryStore,
    path: str,
    *,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> KnowledgeLinks:
    normalized = normalize_path(path)
    if store.knowledge_page(normalized, team_id=team_id, agent_id=agent_id, user_id=user_id) is None:
        raise KnowledgePageNotFoundError(normalized)
    return KnowledgeLinks(
        path=normalized,
        outbound=tuple(
            store.knowledge_links_from(normalized, team_id=team_id, agent_id=agent_id, user_id=user_id)
        ),
        inbound=tuple(
            store.knowledge_links_to(normalized, team_id=team_id, agent_id=agent_id, user_id=user_id)
        ),
    )


def search(
    store: MemoryStore,
    query: str,
    top_k: int = DEFAULT_TOP_K,
    min_score: float = DEFAULT_MIN_SCORE,
    *,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[KnowledgeHit]:
    corpus = store.knowledge_corpus(team_id=team_id, agent_id=agent_id, user_id=user_id)
    return rank_corpus(corpus, query, top_k=top_k, min_score=min_score)


def _require_title(title: str) -> str:
    stripped = title.strip()
    if not stripped:
        raise ValueError(f"knowledge page title must not be blank: {title!r}")
    return stripped
