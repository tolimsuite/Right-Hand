"""HTTP transport for the MCP endpoint: one stateless JSON-RPC exchange per POST."""

from __future__ import annotations

import json
import logging
from collections.abc import Callable

from fastapi import APIRouter, Depends, Request, Response
from fastapi.responses import JSONResponse

from config.api import API_PREFIX
from config.settings import Settings
from entry.mcp_tools import RequestScope, build_tools
from entry.platform_tools import PlatformHttpClientHolder, build_platform_tools
from mcp.server import McpServer, parse_error_reply
from retrieval.embedder import Embedder
from write.persistence import MemoryStore

_logger = logging.getLogger(__name__)

ROUTER_PREFIX = API_PREFIX
PROTOCOL_HEADER = "MCP-Protocol-Version"


def create_mcp_router(
    scope_dependency: Callable[..., RequestScope],
    store_provider: Callable[[], MemoryStore],
    embedder_provider: Callable[[], Embedder | None],
    settings_provider: Callable[[], Settings],
    platform_holder_provider: Callable[[], PlatformHttpClientHolder],
) -> APIRouter:
    router = APIRouter(prefix=ROUTER_PREFIX, tags=["mcp"])

    @router.post("/mcp", response_model=None)
    async def mcp_exchange(
        request: Request,
        scope: RequestScope = Depends(scope_dependency),
    ) -> Response:
        tools = (*build_tools(store_provider(), scope, embedder_provider()),
                 *build_platform_tools(settings_provider(), scope, platform_holder_provider()))
        server = McpServer(tools)
        try:
            message = await request.json()
        except (json.JSONDecodeError, UnicodeDecodeError):
            reply = parse_error_reply()
        else:
            reply = await server.handle_async(
                message, protocol_header=request.headers.get(PROTOCOL_HEADER)
            )
        if reply.body is None:
            return Response(status_code=reply.status_code)
        if 400 <= reply.status_code < 500:
            _logger.info(
                "mcp request failed method=%s path=%s code=%s",
                request.method,
                request.url.path,
                reply.body["error"]["code"],
            )
        return JSONResponse(status_code=reply.status_code, content=reply.body)

    return router
