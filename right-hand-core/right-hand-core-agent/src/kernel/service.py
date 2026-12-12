"""Memory kernel: gate, recall, generate, and record as one mandatory path."""

from __future__ import annotations

import logging
from typing import TYPE_CHECKING

import httpx

from context.assemble import assemble
from contracts.agent_api import (
    KernelChatRequest,
    KernelChatResponse,
    KernelRecallRequest,
    KernelRecallResponse,
    KernelRememberRequest,
)
from llm.chat import InferenceNotConfigured, complete
from moderation.gate import MODERATION_UNAVAILABLE_CODE, AgentRejected, check_request
from write import consolidate as memory_consolidation
from write import store as memory_store

if TYPE_CHECKING:
    from config.settings import Settings
    from write.extraction import AtomExtractor
    from write.persistence import MemoryStore

_logger = logging.getLogger(__name__)

RECALL_TOP_K = 5
UNAVAILABLE_CODE = "MEMORY_KERNEL_UNAVAILABLE"
_UNAVAILABLE_MESSAGE = "memory kernel inference unavailable"


class MemoryKernelError(Exception):

    def __init__(self, code: str, message: str) -> None:
        super().__init__(message)
        self.code = code
        self.message = message


class MemoryKernelRejected(MemoryKernelError): ...


class MemoryKernelUnavailable(MemoryKernelError): ...


def recall_context(
    session_id: str,
    prompt: str,
    *,
    top_k: int = RECALL_TOP_K,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> tuple[str, str]:
    return assemble(
        session_id,
        prompt,
        top_k=top_k,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )


def record_message(
    session_id: str,
    text: str,
    *,
    role: str,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> None:
    memory_store.append(
        session_id,
        text,
        role=role,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )


def consolidate(
    session_id: str,
    *,
    extractor: AtomExtractor | None = None,
    store: MemoryStore | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> None:
    memory_consolidation.consolidate(
        session_id,
        extractor=extractor,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )


def _defer_consolidation(
    session_id: str,
    *,
    store: MemoryStore | None,
    team_id: str,
    agent_id: str,
    user_id: str,
) -> None:
    try:
        consolidate(
            session_id,
            store=store,
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )
    except Exception:
        # Pending L0 entries are retried by the maintenance loop.
        _logger.warning("memory consolidation deferred sessionId=%s", session_id, exc_info=True)


async def _gate(prompt: str, settings: Settings) -> None:
    try:
        await check_request(prompt, settings)
    except AgentRejected as rejected:
        if rejected.code == MODERATION_UNAVAILABLE_CODE:
            raise MemoryKernelUnavailable(rejected.code, rejected.message) from rejected
        raise MemoryKernelRejected(rejected.code, rejected.message) from rejected


def _generation_prompt(recalled: str, persistent: str, prompt: str) -> str:
    sections: list[str] = []
    if persistent:
        sections.append(f"# Persistent memory\n{persistent}")
    if recalled:
        sections.append(f"# Recalled memory\n{recalled}")
    sections.append(f"# Request\n{prompt}")
    return "\n\n".join(sections)


async def recall(
    request: KernelRecallRequest,
    settings: Settings,
    *,
    store: MemoryStore,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> KernelRecallResponse:
    await _gate(request.prompt, settings)
    recalled, persistent = recall_context(
        request.sessionId,
        request.prompt,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    return KernelRecallResponse(
        sessionId=request.sessionId,
        recalled=recalled,
        persistent=persistent,
        prompt=_generation_prompt(recalled, persistent, request.prompt),
    )


def remember(
    request: KernelRememberRequest,
    *,
    store: MemoryStore,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> None:
    record_message(
        request.sessionId,
        request.userText,
        role="user",
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    record_message(
        request.sessionId,
        request.assistantText,
        role="assistant",
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    _defer_consolidation(
        request.sessionId,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )


async def exchange(
    request: KernelChatRequest,
    settings: Settings,
    *,
    store: MemoryStore,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> KernelChatResponse:
    await _gate(request.prompt, settings)
    recalled, persistent = recall_context(
        request.sessionId,
        request.prompt,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    record_message(
        request.sessionId,
        request.prompt,
        role="user",
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    try:
        text, prompt_tokens, completion_tokens = await complete(
            _generation_prompt(recalled, persistent, request.prompt), settings
        )
    except (InferenceNotConfigured, httpx.HTTPError) as error:
        raise MemoryKernelUnavailable(UNAVAILABLE_CODE, _UNAVAILABLE_MESSAGE) from error
    record_message(
        request.sessionId,
        text,
        role="assistant",
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    _defer_consolidation(
        request.sessionId,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    return KernelChatResponse(
        sessionId=request.sessionId,
        text=text,
        promptTokens=prompt_tokens,
        completionTokens=completion_tokens,
    )
