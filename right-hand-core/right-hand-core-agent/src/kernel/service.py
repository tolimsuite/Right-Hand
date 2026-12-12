"""Memory kernel: gate, recall, generate, and record as one mandatory path."""

from __future__ import annotations

import logging
import threading
import weakref
from collections.abc import Sequence
from typing import TYPE_CHECKING

import httpx

from context.assemble import DEFAULT_CONTEXT_BUDGET, assemble, prepend_context
from context.hook_cache import SYSTEM_CHANNEL, HookCache
from contracts.agent_api import (
    KernelChatRequest,
    KernelChatResponse,
    KernelRecallRequest,
    KernelRecallResponse,
    KernelRememberRequest,
)
from llm.chat import InferenceNotConfigured, complete
from moderation.gate import MODERATION_UNAVAILABLE_CODE, AgentRejected, check_request
from retrieval.embedder import Embedder
from retrieval.hybrid import search
from write import consolidate as memory_consolidation
from write import store as memory_store
from write.atoms import MemoryAtom
from write.store import MemoryEntry

if TYPE_CHECKING:
    from config.settings import Settings
    from write.extraction import AtomExtractor
    from write.persistence import MemoryStore

_logger = logging.getLogger(__name__)

RECALL_TOP_K = 5
UNAVAILABLE_CODE = "MEMORY_KERNEL_UNAVAILABLE"
_UNAVAILABLE_MESSAGE = "memory kernel inference unavailable"
_DEFAULT_SCOPE = "*"
# Mirrors the two-channel assembly so a volatile-only recall still carries the usage guidance.
_RECALL_GUIDANCE = "Recalled session memory is reference material; use it only when it matches the request."


class MemoryKernelError(Exception):

    def __init__(self, code: str, message: str) -> None:
        super().__init__(message)
        self.code = code
        self.message = message


class MemoryKernelRejected(MemoryKernelError): ...


class MemoryKernelUnavailable(MemoryKernelError): ...


_stable_caches: "weakref.WeakKeyDictionary[MemoryStore, HookCache]" = weakref.WeakKeyDictionary()
_stable_caches_guard = threading.Lock()


def stable_hook_cache(store: MemoryStore) -> HookCache:
    with _stable_caches_guard:
        cache = _stable_caches.get(store)
        if cache is not None:
            return cache
        reference = weakref.ref(store)

        def load(session_id: str, _channel: str) -> str:
            target = reference()
            if target is None:
                raise RuntimeError("memory_store_released")
            _volatile, stable = assemble(session_id, "", store=target)
            return stable

        cache = HookCache(load)
        _stable_caches[store] = cache
        return cache


def recall_context(
    session_id: str,
    prompt: str,
    *,
    top_k: int = RECALL_TOP_K,
    store: MemoryStore | None = None,
    embedder: Embedder | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> tuple[str, str]:
    if store is None and embedder is None:
        return assemble(
            session_id,
            prompt,
            top_k=top_k,
            store=store,
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )
    recalled = _volatile_context(
        session_id,
        prompt,
        top_k=top_k,
        store=store,
        embedder=embedder,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    stable = _stable_context(
        session_id, store=store, team_id=team_id, agent_id=agent_id, user_id=user_id
    )
    if not stable and recalled:
        return recalled, _RECALL_GUIDANCE
    return recalled, stable


def _volatile_context(
    session_id: str,
    prompt: str,
    *,
    top_k: int,
    store: MemoryStore | None,
    embedder: Embedder | None,
    team_id: str,
    agent_id: str,
    user_id: str,
) -> str:
    if embedder is None:
        return prepend_context(
            session_id,
            prompt,
            top_k=top_k,
            store=store,
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )
    hits = search(
        session_id,
        prompt,
        top_k=top_k,
        embedder=embedder,
        store=store,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
    return _recalled_block([_hit_line(document) for document, _score in hits])


def _hit_line(document: MemoryEntry | MemoryAtom) -> str:
    if isinstance(document, MemoryAtom):
        moment = document.timestamps[-1][:10] if document.timestamps else ""
        suffix = f" (at: {moment})" if moment else ""
        line = f"- [{document.kind}|{document.scene_name}] {document.content}{suffix}"
    else:
        line = f"- {document.message}"
    return _clip_line(line)


def _clip_line(line: str) -> str:
    limit = DEFAULT_CONTEXT_BUDGET.max_chars_per_memory
    if len(line) <= limit:
        return line
    return line[: limit - 1].rstrip() + "…"


def _recalled_block(lines: Sequence[str]) -> str:
    header, footer = "<recalled-memory>", "</recalled-memory>"
    kept: list[str] = []
    for line in lines:
        proposal = "\n".join([header, *kept, line, footer])
        if len(proposal) > DEFAULT_CONTEXT_BUDGET.max_total_chars:
            break
        kept.append(line)
    if not kept:
        return ""
    return "\n".join([header, *kept, footer])


def _stable_context(
    session_id: str,
    *,
    store: MemoryStore | None,
    team_id: str,
    agent_id: str,
    user_id: str,
) -> str:
    if store is None or not _default_scope(team_id, agent_id, user_id):
        _volatile, stable = assemble(
            session_id,
            "",
            store=store,
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )
        return stable
    revision = store.recall_revision(
        session_id, team_id=team_id, agent_id=agent_id, user_id=user_id
    )
    return stable_hook_cache(store).get_or_load(session_id, SYSTEM_CHANNEL, revision)


def _default_scope(team_id: str, agent_id: str, user_id: str) -> bool:
    return team_id == agent_id == user_id == _DEFAULT_SCOPE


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
    embedder: Embedder | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> KernelRecallResponse:
    await _gate(request.prompt, settings)
    recalled, persistent = recall_context(
        request.sessionId,
        request.prompt,
        store=store,
        embedder=embedder,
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
    embedder: Embedder | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> KernelChatResponse:
    await _gate(request.prompt, settings)
    recalled, persistent = recall_context(
        request.sessionId,
        request.prompt,
        store=store,
        embedder=embedder,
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
