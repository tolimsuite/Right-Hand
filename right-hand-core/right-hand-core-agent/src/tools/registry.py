"""Tool registry mapping tool calls to python callables with OpenAI tool schemas."""

from __future__ import annotations

import re
from collections.abc import Callable, Iterable, Mapping
from dataclasses import dataclass, field
from typing import Any

_TOOL_NAME = re.compile(r"^[a-z][a-z0-9_]*$")
_EMPTY_PARAMETERS: dict[str, Any] = {"type": "object", "properties": {}}
Handler = Callable[[Mapping[str, Any]], Any]


@dataclass(frozen=True, slots=True)
class Tool:
    name: str
    description: str
    handler: Handler
    parameters: Mapping[str, Any] = field(default_factory=dict)

    def __post_init__(self) -> None:
        if not isinstance(self.name, str) or not _TOOL_NAME.match(self.name):
            raise ValueError(f"tool_invalid_name: {self.name!r}")
        if not isinstance(self.description, str) or not self.description.strip():
            raise ValueError(f"tool_invalid_description: {self.name}")
        if not callable(self.handler):
            raise ValueError(f"tool_invalid_handler: {self.name}")
        if not isinstance(self.parameters, Mapping):
            raise ValueError(f"tool_invalid_parameters: {self.name}")
        object.__setattr__(self, "parameters", dict(self.parameters))


@dataclass(frozen=True, slots=True)
class ToolCall:
    name: str
    args: Mapping[str, Any] = field(default_factory=dict)


class ToolRegistry:
    def __init__(self) -> None:
        self._tools: dict[str, Tool] = {}

    def register(self, tool: Tool) -> Tool:
        if tool.name in self._tools:
            raise ValueError(f"tool_exists: {tool.name}")
        self._tools[tool.name] = tool
        return tool

    def get(self, name: str) -> Tool:
        tool = self._tools.get(name)
        if tool is None:
            raise LookupError(f"tool_not_found: {name}")
        return tool

    def names(self) -> tuple[str, ...]:
        return tuple(sorted(self._tools))

    def all(self) -> tuple[Tool, ...]:
        return tuple(self._tools[name] for name in self.names())

    def call(self, call: ToolCall) -> Any:
        return self.get(call.name).handler(dict(call.args))


def parse_name_prefixes(raw: str) -> tuple[str, ...]:
    return tuple(part.strip() for part in raw.split(",") if part.strip())


def as_openai_tools(tools: Iterable[Tool]) -> list[dict[str, Any]]:
    return [
        {
            "type": "function",
            "function": {
                "name": tool.name,
                "description": tool.description,
                "parameters": dict(tool.parameters) if tool.parameters else dict(_EMPTY_PARAMETERS),
            },
        }
        for tool in tools
    ]
