"""HTTP transport for the memory kernel faces."""

from __future__ import annotations

import logging
from collections.abc import Callable
from typing import TYPE_CHECKING, Protocol

from fastapi import APIRouter, Depends, Request, Response
from fastapi.responses import JSONResponse

from config.api import API_PREFIX
from config.settings import Settings
from contracts.agent_api import (
    KernelChatRequest,
    KernelChatResponse,
    KernelRecallRequest,
    KernelRecallResponse,
    KernelRememberRequest,
)
from kernel.service import (
    MemoryKernelError,
    MemoryKernelUnavailable,
    exchange,
    recall,
    remember,
)

if TYPE_CHECKING:
    from write.persistence import MemoryStore

_logger = logging.getLogger(__name__)

ROUTER_PREFIX = API_PREFIX + "/kernel"


class RequestScope(Protocol):
    team_id: str
    agent_id: str
    user_id: str


def create_kernel_router(
    settings_provider: Callable[[], Settings],
    store_provider: Callable[[], MemoryStore],
    scope_dependency: Callable[..., RequestScope],
) -> APIRouter:
    router = APIRouter(prefix=ROUTER_PREFIX, tags=["kernel"])

    @router.post("/chat", response_model=KernelChatResponse)
    async def kernel_chat(
        request: KernelChatRequest,
        scope: RequestScope = Depends(scope_dependency),
    ) -> KernelChatResponse:
        return await exchange(
            request,
            settings_provider(),
            store=store_provider(),
            team_id=scope.team_id,
            agent_id=scope.agent_id,
            user_id=scope.user_id,
        )

    @router.post("/recall", response_model=KernelRecallResponse)
    async def kernel_recall(
        request: KernelRecallRequest,
        scope: RequestScope = Depends(scope_dependency),
    ) -> KernelRecallResponse:
        return await recall(
            request,
            settings_provider(),
            store=store_provider(),
            team_id=scope.team_id,
            agent_id=scope.agent_id,
            user_id=scope.user_id,
        )

    @router.post("/remember", status_code=204, response_class=Response)
    def kernel_remember(
        request: KernelRememberRequest,
        scope: RequestScope = Depends(scope_dependency),
    ) -> Response:
        remember(
            request,
            store=store_provider(),
            team_id=scope.team_id,
            agent_id=scope.agent_id,
            user_id=scope.user_id,
        )
        return Response(status_code=204)

    return router


def memory_kernel_error_handler(request: Request, error: MemoryKernelError) -> JSONResponse:
    status = 503 if isinstance(error, MemoryKernelUnavailable) else 400
    if status >= 500:
        _logger.error("memory kernel failed path=%s code=%s", request.url.path, error.code)
    else:
        _logger.info("memory kernel rejected path=%s code=%s", request.url.path, error.code)
    return JSONResponse(status_code=status, content={"code": error.code, "message": error.message})
