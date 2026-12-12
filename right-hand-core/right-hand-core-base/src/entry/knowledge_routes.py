"""HTTP transport for the knowledge base: ingest, listing, read, search, sources, and the link graph."""

from __future__ import annotations

import logging
from collections.abc import Awaitable, Callable
from functools import lru_cache
from typing import Annotated, Protocol
from urllib.parse import quote

from fastapi import APIRouter, Depends, Query, Request, Response
from fastapi.responses import JSONResponse
from fastapi.routing import APIRoute
from pydantic import BaseModel, Field, StringConstraints

from config.api import API_PREFIX
from config.settings import Settings
from knowledge import service
from knowledge.chunk_search import ChunkHit
from knowledge.errors import (
    KnowledgeError,
    KnowledgeMediaTypeError,
    KnowledgePageNotFoundError,
    KnowledgePathError,
    KnowledgeSourceNotFoundError,
)
from knowledge.pages import KnowledgePage
from knowledge.search import DEFAULT_MIN_SCORE, DEFAULT_TOP_K, KnowledgeHit
from retrieval.embedder import Embedder, build_embedder
from write.persistence import MemoryStore

_logger = logging.getLogger(__name__)

ROUTER_PREFIX = API_PREFIX + "/knowledge"
_PageTitle = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1)]


class RequestScope(Protocol):
    team_id: str
    agent_id: str
    user_id: str


class KnowledgePageWrite(BaseModel):
    path: str = Field(min_length=1)
    content: str
    title: _PageTitle | None = None


class KnowledgeIngestRequest(BaseModel):
    path: str = Field(min_length=1)
    content: str = Field(min_length=1)
    mediaType: str = Field(default=service.DEFAULT_MEDIA_TYPE, min_length=1)
    title: _PageTitle | None = None


class KnowledgeIngestView(BaseModel):
    path: str
    title: str
    revision: int
    updatedAt: str
    mediaType: str
    chunkCount: int
    embeddedChunks: int


class KnowledgePageSummaryView(BaseModel):
    path: str
    title: str
    revision: int
    updatedAt: str


class KnowledgePageView(KnowledgePageSummaryView):
    content: str


class KnowledgePageListView(BaseModel):
    items: list[KnowledgePageSummaryView]
    page: int
    size: int
    total: int


class KnowledgeSearchRequest(BaseModel):
    query: str = Field(min_length=1)
    topK: int = Field(default=DEFAULT_TOP_K, ge=1, le=50)
    minScore: float = Field(default=DEFAULT_MIN_SCORE, ge=0.0, le=1.0)


class KnowledgeSearchHitView(BaseModel):
    path: str
    title: str
    revision: int
    updatedAt: str
    score: float


class KnowledgeChunkHitView(BaseModel):
    path: str
    title: str
    revision: int
    chunkIndex: int
    chunkId: str
    reference: str
    score: float
    snippet: str


class KnowledgeSearchResponse(BaseModel):
    hits: list[KnowledgeSearchHitView]
    chunks: list[KnowledgeChunkHitView]


class KnowledgeSourceView(BaseModel):
    path: str
    title: str
    revision: int
    updatedAt: str
    chunkCount: int
    embeddedChunks: int


class KnowledgeSourceListView(BaseModel):
    items: list[KnowledgeSourceView]
    page: int
    size: int
    total: int


class KnowledgeLinksView(BaseModel):
    path: str
    outbound: list[str]
    inbound: list[str]


def _error_response(request: Request, error: KnowledgeError, status_code: int) -> JSONResponse:
    _logger.info(
        "knowledge request failed method=%s path=%s code=%s",
        request.method,
        request.url.path,
        error.code,
    )
    return JSONResponse(status_code=status_code, content={"code": error.code, "message": str(error)})


class KnowledgeRoute(APIRoute):
    def get_route_handler(self) -> Callable[[Request], Awaitable[Response]]:
        handler = super().get_route_handler()

        async def translate(request: Request) -> Response:
            try:
                return await handler(request)
            except KnowledgePathError as error:
                return _error_response(request, error, 400)
            except KnowledgeMediaTypeError as error:
                return _error_response(request, error, 415)
            except KnowledgePageNotFoundError as error:
                return _error_response(request, error, 404)
            except KnowledgeSourceNotFoundError as error:
                return _error_response(request, error, 404)

        return translate


@lru_cache(maxsize=1)
def _default_settings() -> Settings:
    return Settings()


def _configured_embedder() -> Embedder | None:
    settings = _default_settings()
    if settings.embedding_base_url is None or settings.embedding_api_key is None:
        return None
    return build_embedder(settings)


def create_knowledge_router(
    scope_dependency: Callable[..., RequestScope],
    store_provider: Callable[[], MemoryStore],
    embedder_provider: Callable[[], Embedder | None] | None = None,
) -> APIRouter:
    router = APIRouter(prefix=ROUTER_PREFIX, tags=["knowledge"], route_class=KnowledgeRoute)

    def provide_embedder() -> Embedder | None:
        if embedder_provider is not None:
            return embedder_provider()
        return _configured_embedder()

    @router.post("/ingest", status_code=201)
    def ingest_document(
        body: KnowledgeIngestRequest,
        response: Response,
        scope: RequestScope = Depends(scope_dependency),
    ) -> KnowledgeIngestView:
        result = service.ingest_document(
            store_provider(),
            body.path,
            body.content,
            body.mediaType,
            body.title,
            embedder=provide_embedder(),
            **_scope_kwargs(scope),
        )
        response.headers["Location"] = f"{ROUTER_PREFIX}/pages/{quote(result.page.path)}"
        return _ingest_view(result)

    @router.post("/pages", status_code=201)
    def ingest_page(
        body: KnowledgePageWrite,
        response: Response,
        scope: RequestScope = Depends(scope_dependency),
    ) -> KnowledgePageView:
        record = service.ingest(
            store_provider(),
            body.path,
            body.content,
            body.title,
            **_scope_kwargs(scope),
        )
        response.headers["Location"] = f"{ROUTER_PREFIX}/pages/{quote(record.path)}"
        return _page_view(record)

    @router.get("/pages")
    def list_pages(
        page: int = Query(default=1, ge=1),
        size: int = Query(default=service.DEFAULT_PAGE_SIZE, ge=1, le=service.MAX_PAGE_SIZE),
        scope: RequestScope = Depends(scope_dependency),
    ) -> KnowledgePageListView:
        result = service.list_pages(store_provider(), page, size, **_scope_kwargs(scope))
        return KnowledgePageListView(
            items=[_summary_view(record) for record in result.items],
            page=result.page,
            size=result.size,
            total=result.total,
        )

    @router.get("/sources")
    def list_sources(
        page: int = Query(default=1, ge=1),
        size: int = Query(default=service.DEFAULT_PAGE_SIZE, ge=1, le=service.MAX_PAGE_SIZE),
        scope: RequestScope = Depends(scope_dependency),
    ) -> KnowledgeSourceListView:
        result = service.sources(store_provider(), page, size, **_scope_kwargs(scope))
        return KnowledgeSourceListView(
            items=[_source_view(source) for source in result.items],
            page=result.page,
            size=result.size,
            total=result.total,
        )

    @router.delete("/sources/{path:path}", status_code=204)
    def delete_source(
        path: str,
        scope: RequestScope = Depends(scope_dependency),
    ) -> Response:
        service.delete_source(store_provider(), path, **_scope_kwargs(scope))
        return Response(status_code=204)

    @router.post("/search")
    def search_pages(
        body: KnowledgeSearchRequest,
        scope: RequestScope = Depends(scope_dependency),
    ) -> KnowledgeSearchResponse:
        store = store_provider()
        hits = service.search(
            store,
            body.query,
            body.topK,
            body.minScore,
            **_scope_kwargs(scope),
        )
        chunk_hits = service.search_chunks(
            store,
            body.query,
            body.topK,
            body.minScore,
            embedder=provide_embedder(),
            **_scope_kwargs(scope),
        )
        return KnowledgeSearchResponse(
            hits=[_hit_view(hit) for hit in hits],
            chunks=[_chunk_hit_view(hit) for hit in chunk_hits],
        )

    @router.get("/pages/{path:path}/links")
    def page_links(
        path: str,
        scope: RequestScope = Depends(scope_dependency),
    ) -> KnowledgeLinksView:
        graph = service.links(store_provider(), path, **_scope_kwargs(scope))
        return KnowledgeLinksView(path=graph.path, outbound=list(graph.outbound), inbound=list(graph.inbound))

    @router.get("/pages/{path:path}")
    def read_page(
        path: str,
        scope: RequestScope = Depends(scope_dependency),
    ) -> KnowledgePageView:
        return _page_view(service.page(store_provider(), path, **_scope_kwargs(scope)))

    return router


def _scope_kwargs(scope: RequestScope) -> dict[str, str]:
    return {"team_id": scope.team_id, "agent_id": scope.agent_id, "user_id": scope.user_id}


def _summary_view(record: KnowledgePage) -> KnowledgePageSummaryView:
    return KnowledgePageSummaryView(
        path=record.path,
        title=record.title,
        revision=record.revision,
        updatedAt=record.updated_at.isoformat(),
    )


def _page_view(record: KnowledgePage) -> KnowledgePageView:
    return KnowledgePageView(
        path=record.path,
        title=record.title,
        content=record.content,
        revision=record.revision,
        updatedAt=record.updated_at.isoformat(),
    )


def _ingest_view(result: service.IngestResult) -> KnowledgeIngestView:
    return KnowledgeIngestView(
        path=result.page.path,
        title=result.page.title,
        revision=result.page.revision,
        updatedAt=result.page.updated_at.isoformat(),
        mediaType=result.media_type,
        chunkCount=result.chunk_count,
        embeddedChunks=result.embedded_chunks,
    )


def _source_view(source: service.SourceSummary) -> KnowledgeSourceView:
    return KnowledgeSourceView(
        path=source.path,
        title=source.title,
        revision=source.revision,
        updatedAt=source.updated_at.isoformat(),
        chunkCount=source.chunk_count,
        embeddedChunks=source.embedded_chunks,
    )


def _hit_view(hit: KnowledgeHit) -> KnowledgeSearchHitView:
    page = hit.page
    return KnowledgeSearchHitView(
        path=page.path,
        title=page.title,
        revision=page.revision,
        updatedAt=page.updated_at.isoformat(),
        score=hit.score,
    )


def _chunk_hit_view(hit: ChunkHit) -> KnowledgeChunkHitView:
    chunk = hit.chunk
    return KnowledgeChunkHitView(
        path=chunk.path,
        title=chunk.title,
        revision=chunk.revision,
        chunkIndex=chunk.index,
        chunkId=chunk.chunk_id,
        reference=chunk.reference,
        score=hit.score,
        snippet=chunk.content,
    )
