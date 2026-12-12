"""Knowledge base use cases: ingest documents, read and list pages, follow links, and search."""

from __future__ import annotations

import logging
from collections.abc import Sequence
from dataclasses import dataclass
from datetime import datetime

from knowledge.chunk_search import ChunkHit, rank_chunks
from knowledge.chunks import KnowledgeChunk, chunk_content, clean_content, normalize_media_type
from knowledge.errors import KnowledgePageNotFoundError, KnowledgeSourceNotFoundError
from knowledge.pages import KnowledgePage, derive_title, extract_links, normalize_path
from knowledge.search import DEFAULT_MIN_SCORE, DEFAULT_TOP_K, KnowledgeHit, rank_corpus
from retrieval.embedder import Embedder, MemoryRecallError
from write.persistence import MemoryStore

_logger = logging.getLogger(__name__)

DEFAULT_PAGE_SIZE = 20
MAX_PAGE_SIZE = 100
DEFAULT_MEDIA_TYPE = "text/markdown"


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


@dataclass(frozen=True, slots=True)
class IngestResult:
    page: KnowledgePage
    media_type: str
    chunk_count: int
    embedded_chunks: int


@dataclass(frozen=True, slots=True)
class SourceSummary:
    path: str
    title: str
    revision: int
    updated_at: datetime
    chunk_count: int
    embedded_chunks: int


@dataclass(frozen=True, slots=True)
class SourceSlice:
    items: tuple[SourceSummary, ...]
    page: int
    size: int
    total: int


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


def ingest_document(
    store: MemoryStore,
    path: str,
    content: str,
    media_type: str = DEFAULT_MEDIA_TYPE,
    title: str | None = None,
    *,
    embedder: Embedder | None = None,
    now: datetime | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> IngestResult:
    resolved_type = normalize_media_type(media_type)
    cleaned = clean_content(content, markdown=resolved_type == "text/markdown")
    record = ingest(store, path, content, title, now=now, team_id=team_id, agent_id=agent_id, user_id=user_id)
    texts = chunk_content(cleaned)
    existing = [
        chunk
        for chunk in store.knowledge_chunks(team_id=team_id, agent_id=agent_id, user_id=user_id)
        if chunk.path == record.path
    ]
    if _chunks_current(existing, record.revision, texts) and not _vectors_missing(existing, embedder):
        embedded = sum(1 for chunk in existing if chunk.vector)
        return IngestResult(
            page=record,
            media_type=resolved_type,
            chunk_count=len(existing),
            embedded_chunks=embedded,
        )
    vectors = _embed_chunks(embedder, texts, record.path)
    store.save_knowledge_chunks(
        record.path,
        record.title,
        record.revision,
        list(zip(texts, vectors)),
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    return IngestResult(
        page=record,
        media_type=resolved_type,
        chunk_count=len(texts),
        embedded_chunks=sum(1 for vector in vectors if vector is not None),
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


def search_chunks(
    store: MemoryStore,
    query: str,
    top_k: int = DEFAULT_TOP_K,
    min_score: float = DEFAULT_MIN_SCORE,
    *,
    embedder: Embedder | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> list[ChunkHit]:
    corpus = store.knowledge_chunk_corpus(team_id=team_id, agent_id=agent_id, user_id=user_id)
    return rank_chunks(corpus, query, top_k=top_k, min_score=min_score, embedder=embedder)


def sources(
    store: MemoryStore,
    page_number: int = 1,
    size: int = DEFAULT_PAGE_SIZE,
    *,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> SourceSlice:
    if page_number < 1:
        raise ValueError(f"page number must be at least 1: {page_number}")
    if not 1 <= size <= MAX_PAGE_SIZE:
        raise ValueError(f"page size must be between 1 and {MAX_PAGE_SIZE}: {size}")
    records = store.knowledge_pages(team_id=team_id, agent_id=agent_id, user_id=user_id)
    stats = store.knowledge_chunk_stats(team_id=team_id, agent_id=agent_id, user_id=user_id)
    start = (page_number - 1) * size
    items = tuple(
        SourceSummary(
            path=record.path,
            title=record.title,
            revision=record.revision,
            updated_at=record.updated_at,
            chunk_count=stats.get(record.path, (0, 0))[0],
            embedded_chunks=stats.get(record.path, (0, 0))[1],
        )
        for record in records[start:start + size]
    )
    return SourceSlice(items=items, page=page_number, size=size, total=len(records))


def delete_source(
    store: MemoryStore,
    path: str,
    *,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> None:
    normalized = normalize_path(path)
    if not store.delete_knowledge_page(normalized, team_id=team_id, agent_id=agent_id, user_id=user_id):
        raise KnowledgeSourceNotFoundError(normalized)


def _chunks_current(chunks: Sequence[KnowledgeChunk], revision: int, texts: tuple[str, ...]) -> bool:
    if not chunks:
        return not texts
    if len(chunks) != len(texts):
        return False
    if any(chunk.revision != revision for chunk in chunks):
        return False
    return [chunk.content for chunk in chunks] == list(texts)


def _vectors_missing(chunks: Sequence[KnowledgeChunk], embedder: Embedder | None) -> bool:
    # Re-ingesting after the embedding gateway becomes available backfills vectors without a content change.
    return embedder is not None and bool(chunks) and not any(chunk.vector for chunk in chunks)


def _embed_chunks(
    embedder: Embedder | None,
    texts: tuple[str, ...],
    path: str,
) -> list[tuple[float, ...] | None]:
    empty: list[tuple[float, ...] | None] = [None] * len(texts)
    if embedder is None or not texts:
        return empty
    try:
        vectors = embedder(list(texts))
    except MemoryRecallError as error:
        _logger.warning("knowledge embedding skipped path=%s error=%s", path, error)
        return empty
    dimensions = {len(vector) for vector in vectors}
    if len(vectors) != len(texts) or len(dimensions) != 1 or 0 in dimensions:
        _logger.warning("knowledge embedding skipped path=%s reason=invalid_shape chunks=%d", path, len(texts))
        return empty
    return [tuple(float(value) for value in vector) for vector in vectors]


def _require_title(title: str) -> str:
    stripped = title.strip()
    if not stripped:
        raise ValueError(f"knowledge page title must not be blank: {title!r}")
    return stripped
