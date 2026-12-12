"""Optional LLM atom extraction whose validated output replaces the deterministic extractor."""

from __future__ import annotations

import json
import re
from collections.abc import Callable, Sequence
from dataclasses import dataclass
from typing import Protocol

from write.atoms import ATOM_KINDS, AtomKind
from write.store import MemoryEntry

MAX_SCENE_NAME_CHARS = 64
DEFAULT_MAX_MESSAGES = 40
SCENE_FALLBACK = "general"
_SCENE_UNSAFE = re.compile(r"[^0-9a-z\u4e00-\u9fff._-]+")

EXTRACTION_INSTRUCTIONS = """Extract durable assistant memory from the conversation messages below.
Return only a JSON array; no prose and no code fence. Every item has these fields:
- "content": one self-contained statement that still makes sense outside this conversation
- "kind": "persona" (stable user traits, preferences, skills), "instruction" (long-lived behavior
  rules for the assistant), or "episodic" (concrete events, decisions, plans)
- "priority": integer 0-100; higher means more important to recall later
- "sceneName": short stable topic label shared by related memories
- "sourceMessageIds": ids of the messages the memory was derived from
Merge strongly related messages into one memory. Skip small talk, one-off requests, assistant
self-description, and content that is not durable. Write content and sceneName in the language of
the messages.

Messages:
"""


class ExtractionError(RuntimeError):
    pass


@dataclass(frozen=True, slots=True)
class ExtractedMemory:
    content: str
    kind: AtomKind
    priority: int
    source_message_ids: tuple[str, ...]
    scene_name: str = SCENE_FALLBACK

    def __post_init__(self) -> None:
        if not self.content.strip():
            raise ValueError(f"extracted memory content must not be blank: {self.content!r}")
        if self.kind not in ATOM_KINDS:
            raise ValueError(f"extracted memory kind is not supported: {self.kind!r}")
        if isinstance(self.priority, bool) or not isinstance(self.priority, int) or not 0 <= self.priority <= 100:
            raise ValueError(f"extracted memory priority must be an integer between 0 and 100: {self.priority!r}")
        if not self.source_message_ids or not all(
            isinstance(message_id, str) and message_id for message_id in self.source_message_ids
        ):
            raise ValueError(f"extracted memory source_message_ids must be non-empty ids: {self.source_message_ids!r}")
        if not self.scene_name.strip():
            raise ValueError(f"extracted memory scene name must not be blank: {self.scene_name!r}")


class AtomExtractor(Protocol):
    def extract(self, entries: Sequence[MemoryEntry]) -> Sequence[ExtractedMemory] | None: ...


def sanitize_scene_name(raw: str) -> str:
    collapsed = " ".join(raw.split()).lower()
    cleaned = _SCENE_UNSAFE.sub("-", collapsed).strip("-._")
    return cleaned[:MAX_SCENE_NAME_CHARS].strip("-._") or SCENE_FALLBACK


def build_llm_extractor(
    runner: Callable[[str], str],
    *,
    max_messages: int = DEFAULT_MAX_MESSAGES,
) -> AtomExtractor:
    if max_messages < 1:
        raise ValueError(f"max_messages must be at least 1: {max_messages}")
    return _LlmExtractor(runner, max_messages)


class _LlmExtractor:
    __slots__ = ("_max_messages", "_runner")

    def __init__(self, runner: Callable[[str], str], max_messages: int) -> None:
        self._runner = runner
        self._max_messages = max_messages

    def extract(self, entries: Sequence[MemoryEntry]) -> Sequence[ExtractedMemory] | None:
        if not entries:
            return []
        # A batch larger than one prompt cannot be extracted faithfully; the caller then consumes it deterministically.
        if len(entries) > self._max_messages:
            return None
        prompt = EXTRACTION_INSTRUCTIONS + _render_messages(entries)
        try:
            response = self._runner(prompt)
        except Exception as error:
            # The runner is the external gateway boundary; any transport failure degrades to deterministic extraction.
            raise ExtractionError(f"extraction runner failed: {error}") from error
        return _parse_response(response, entries)


def _render_messages(entries: Sequence[MemoryEntry]) -> str:
    lines = [
        f"[{entry.message_id}] {entry.role}: {' '.join(entry.message.split())}"
        for entry in entries
    ]
    return "\n".join(lines)


def _parse_response(response: str, entries: Sequence[MemoryEntry]) -> list[ExtractedMemory]:
    payload = _parse_json(response)
    if isinstance(payload, dict) and set(payload) == {"memories"}:
        payload = payload["memories"]
    if not isinstance(payload, list):
        raise ExtractionError(f"extraction result must be a JSON array: {type(payload).__name__}")
    known_ids = {entry.message_id for entry in entries}
    memories: list[ExtractedMemory] = []
    for index, item in enumerate(payload):
        try:
            memories.append(_parse_item(item, known_ids))
        except (KeyError, TypeError, ValueError) as error:
            raise ExtractionError(f"invalid extraction item at index {index}: {error}") from error
    return memories


def _parse_item(item: object, known_ids: set[str]) -> ExtractedMemory:
    if not isinstance(item, dict):
        raise ValueError(f"item must be an object: {type(item).__name__}")
    content = item["content"]
    if not isinstance(content, str):
        raise ValueError(f"content must be text: {type(content).__name__}")
    kind = item["kind"]
    priority = item["priority"]
    if isinstance(priority, float) and priority.is_integer():
        priority = int(priority)
    scene_name = item["sceneName"]
    if not isinstance(scene_name, str) or not scene_name.strip():
        raise ValueError(f"sceneName must be non-empty text: {scene_name!r}")
    raw_sources = item.get("sourceMessageIds")
    if raw_sources is None:
        raw_sources = sorted(known_ids)
    if not isinstance(raw_sources, list) or not all(isinstance(identifier, str) for identifier in raw_sources):
        raise ValueError(f"sourceMessageIds must be a text array: {raw_sources!r}")
    unknown = [identifier for identifier in raw_sources if identifier not in known_ids]
    if unknown:
        raise ValueError(f"sourceMessageIds reference messages outside the batch: {unknown!r}")
    return ExtractedMemory(
        content=" ".join(content.split()),
        kind=kind,
        priority=priority,
        source_message_ids=tuple(raw_sources),
        scene_name=sanitize_scene_name(scene_name),
    )


def _parse_json(response: str) -> object:
    body = _strip_code_fence(response)
    try:
        return json.loads(body)
    except json.JSONDecodeError as error:
        raise ExtractionError(f"extraction result is not valid JSON: {error}") from error


def _strip_code_fence(response: str) -> str:
    stripped = response.strip()
    if not stripped.startswith("```"):
        return stripped
    newline = stripped.find("\n")
    if newline == -1:
        raise ExtractionError("extraction result code fence is not closed")
    body = stripped[newline + 1 :].rstrip()
    if not body.endswith("```"):
        raise ExtractionError("extraction result code fence is not closed")
    return body[:-3].strip()
