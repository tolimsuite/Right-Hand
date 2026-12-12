"""Subagent execution contract plus an inline, bounded tool-loop implementation."""

from __future__ import annotations

import json
import logging
import re
from abc import ABC, abstractmethod
from collections.abc import Callable, Mapping, Sequence
from concurrent.futures import ThreadPoolExecutor
from concurrent.futures import TimeoutError as FutureTimeoutError
from dataclasses import dataclass, field
from typing import Any, Protocol

from tools.registry import Tool, ToolRegistry, parse_name_prefixes

_logger = logging.getLogger(__name__)

MAX_SUBAGENT_DEPTH = 3
MAX_SUBAGENT_STEPS = 6
DEFAULT_TOOL_TIMEOUT_SECONDS = 20.0
DEFAULT_TOOL_ATTEMPTS = 2
_TOOL_CALL = re.compile(r"```tool\n(?P<body>.*?)\n```", re.DOTALL)


class SubagentDepthExceeded(ValueError):
    pass


class SubagentCancelled(RuntimeError):
    pass


class NamedTool(Protocol):
    name: str
    description: str


@dataclass(frozen=True, slots=True)
class DeclaredTool:
    name: str
    description: str = ""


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


@dataclass(frozen=True, slots=True)
class _ToolInvocation:
    name: str
    arguments: dict[str, Any]


class SubagentRunner(ABC):
    @abstractmethod
    def run_subagent(
        self,
        parent_ctx: ParentContext,
        task_prompt: str,
        tools: Sequence[NamedTool] = (),
    ) -> SubagentResult: ...


class InlineSubagentRunner(SubagentRunner):
    """Runs a child agent through the generate seam with a bounded textual tool loop."""

    def __init__(
        self,
        generate: Callable[[str], str],
        *,
        tools: ToolRegistry | None = None,
        allowlist: str = "",
        tool_timeout_seconds: float = DEFAULT_TOOL_TIMEOUT_SECONDS,
        tool_max_attempts: int = DEFAULT_TOOL_ATTEMPTS,
        cancelled: Callable[[], bool] | None = None,
    ) -> None:
        if tool_timeout_seconds <= 0:
            raise ValueError(f"tool_timeout_seconds must be positive: {tool_timeout_seconds}")
        if tool_max_attempts < 1:
            raise ValueError(f"tool_max_attempts must be at least 1: {tool_max_attempts}")
        self._generate = generate
        self._tools = tools
        self._allowlist = parse_name_prefixes(allowlist)
        self._tool_timeout_seconds = tool_timeout_seconds
        self._tool_max_attempts = tool_max_attempts
        self._cancelled = cancelled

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
        admitted = self._admitted_tools(tools)
        prompt = _generation_prompt(task_prompt.strip(), admitted)
        for _step in range(MAX_SUBAGENT_STEPS):
            self._raise_if_cancelled()
            output = self._generate(prompt).strip()
            try:
                invocation = _tool_invocation(output) if admitted else None
            except ValueError as error:
                prompt = _with_observation(prompt, output, {"error": str(error)})
                continue
            if invocation is None:
                if not output:
                    raise RuntimeError("subagent_empty_result")
                parent_ctx.record("subagent", output)
                return SubagentResult(
                    task_prompt=task_prompt.strip(), text=output, depth=child.depth, context=child
                )
            prompt = _with_observation(prompt, output, self._invoke(admitted, invocation, child.session_id))
        raise RuntimeError("subagent_tool_step_limit")

    def _admitted_tools(self, tools: Sequence[NamedTool]) -> list[Tool]:
        if self._tools is None:
            return []
        admitted: list[Tool] = []
        for named in tools:
            if not any(named.name.startswith(prefix) for prefix in self._allowlist):
                continue
            try:
                admitted.append(self._tools.get(named.name))
            except LookupError:
                continue
        return admitted

    def _invoke(
        self, admitted: Sequence[Tool], invocation: _ToolInvocation, session_id: str
    ) -> dict[str, Any]:
        tool = next((item for item in admitted if item.name == invocation.name), None)
        if tool is None:
            return {"error": f"tool_not_available: {invocation.name}"}
        attempt = 1
        while True:
            self._raise_if_cancelled()
            try:
                result = self._call_with_timeout(tool, invocation.arguments)
            except (LookupError, ValueError) as error:
                return {"error": str(error)}
            except FutureTimeoutError:
                _logger.warning(
                    "subagent tool timed out sessionId=%s name=%s attempt=%d/%d",
                    session_id,
                    tool.name,
                    attempt,
                    self._tool_max_attempts,
                )
                return {"error": "tool_timeout"}
            except Exception as error:
                if attempt >= self._tool_max_attempts:
                    _logger.warning(
                        "subagent tool failed sessionId=%s name=%s attempt=%d/%d code=%s",
                        session_id,
                        tool.name,
                        attempt,
                        self._tool_max_attempts,
                        type(error).__name__,
                    )
                    return {"error": "tool_failed", "cause": type(error).__name__}
                attempt += 1
                continue
            try:
                return _tool_payload(result)
            except ValueError as error:
                return {"error": str(error)}

    def _call_with_timeout(self, tool: Tool, arguments: Mapping[str, Any]) -> Any:
        # A timed-out call is abandoned like the main graph does; its worker thread is not reused.
        pool = ThreadPoolExecutor(max_workers=1)
        try:
            future = pool.submit(tool.handler, dict(arguments))
            return future.result(timeout=self._tool_timeout_seconds)
        finally:
            pool.shutdown(wait=False)

    def _raise_if_cancelled(self) -> None:
        if self._cancelled is not None and self._cancelled():
            raise SubagentCancelled("subagent_cancelled")


def _generation_prompt(task_prompt: str, tools: Sequence[Tool]) -> str:
    sections = [task_prompt]
    if tools:
        sections.append("# Tools")
        sections.extend(f"- {tool.name}: {tool.description}" for tool in tools)
        sections.append(
            "To call a tool reply with exactly one fenced block:\n"
            "```tool\n"
            '{"name": "<tool>", "arguments": {}}\n'
            "```\n"
            "Otherwise reply with the final answer."
        )
    return "\n\n".join(sections)


def _tool_invocation(output: str) -> _ToolInvocation | None:
    match = _TOOL_CALL.search(output)
    if match is None:
        return None
    try:
        document = json.loads(match.group("body"))
    except json.JSONDecodeError as error:
        raise ValueError("subagent_invalid_tool_call") from error
    if not isinstance(document, Mapping):
        raise ValueError("subagent_invalid_tool_call")
    name = document.get("name")
    arguments = document.get("arguments", {})
    if not isinstance(name, str) or not name.strip() or not isinstance(arguments, Mapping):
        raise ValueError("subagent_invalid_tool_call")
    return _ToolInvocation(name=name.strip(), arguments=dict(arguments))


def _with_observation(prompt: str, output: str, observation: Mapping[str, Any]) -> str:
    rendered = json.dumps(dict(observation), ensure_ascii=False, default=str)
    return f"{prompt}\n\n# Answer\n{output}\n\n# Observation\n{rendered}"


def _tool_payload(result: Any) -> dict[str, Any]:
    if isinstance(result, Mapping):
        return dict(result)
    if isinstance(result, str):
        return {"result": result}
    raise ValueError(f"tool_invalid_result: {type(result).__name__}")
