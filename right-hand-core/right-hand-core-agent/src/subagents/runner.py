"""Subagent execution contract plus an inline, tool-listing implementation."""

from __future__ import annotations

from abc import ABC, abstractmethod
from collections.abc import Callable, Sequence
from dataclasses import dataclass, field
from typing import Protocol

MAX_SUBAGENT_DEPTH = 3


class SubagentDepthExceeded(RuntimeError):
    pass


class NamedTool(Protocol):
    name: str
    description: str


@dataclass(frozen=True, slots=True)
class TranscriptEntry:
    role: str
    content: str


@dataclass(slots=True)
class ParentContext:
    session_id: str
    depth: int = 0
    transcript: list[TranscriptEntry] = field(default_factory=list)

    def __post_init__(self) -> None:
        if not isinstance(self.session_id, str) or not self.session_id.strip():
            raise ValueError("subagent_invalid_context: session_id")
        if isinstance(self.depth, bool) or not isinstance(self.depth, int) or self.depth < 0:
            raise ValueError(f"subagent_invalid_context: depth {self.depth!r}")

    def record(self, role: str, content: str) -> TranscriptEntry:
        if not isinstance(role, str) or not role.strip():
            raise ValueError("subagent_invalid_transcript_entry: role")
        if not isinstance(content, str) or not content.strip():
            raise ValueError("subagent_invalid_transcript_entry: content")
        entry = TranscriptEntry(role=role, content=content)
        self.transcript.append(entry)
        return entry

    def child(self) -> ParentContext:
        return ParentContext(session_id=self.session_id, depth=self.depth + 1)


@dataclass(frozen=True, slots=True)
class SubagentResult:
    task_prompt: str
    text: str
    depth: int
    context: ParentContext


class SubagentRunner(ABC):
    @abstractmethod
    def run_subagent(
        self,
        parent_ctx: ParentContext,
        task_prompt: str,
        tools: Sequence[NamedTool] = (),
    ) -> SubagentResult: ...


class InlineSubagentRunner(SubagentRunner):
    def __init__(self, generate: Callable[[str], str]) -> None:
        self._generate = generate

    def run_subagent(
        self,
        parent_ctx: ParentContext,
        task_prompt: str,
        tools: Sequence[NamedTool] = (),
    ) -> SubagentResult:
        if not isinstance(task_prompt, str) or not task_prompt.strip():
            raise ValueError("subagent_empty_prompt")
        if parent_ctx.depth >= MAX_SUBAGENT_DEPTH:
            raise SubagentDepthExceeded(f"subagent_depth_exceeded: {MAX_SUBAGENT_DEPTH}")
        child = parent_ctx.child()
        text = self._generate(_generation_prompt(task_prompt.strip(), tools)).strip()
        if not text:
            raise RuntimeError("subagent_empty_result")
        parent_ctx.record("subagent", text)
        return SubagentResult(task_prompt=task_prompt.strip(), text=text, depth=child.depth, context=child)


def _generation_prompt(task_prompt: str, tools: Sequence[NamedTool]) -> str:
    sections = [task_prompt]
    if tools:
        sections.append("# Tools")
        for tool in tools:
            name = getattr(tool, "name", None)
            description = getattr(tool, "description", None)
            if not isinstance(name, str) or not name.strip() or not isinstance(description, str):
                raise ValueError(f"subagent_invalid_tool: {tool!r}")
            sections.append(f"- {name.strip()}: {description.strip()}")
    return "\n\n".join(sections)
