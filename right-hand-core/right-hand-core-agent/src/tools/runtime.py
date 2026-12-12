"""Assembly of the per-run tool registry from built-ins, MCP servers, and the browser."""

from __future__ import annotations

from collections.abc import Sequence
from typing import TYPE_CHECKING

from browser.tools import register_browser_tools
from mcp.manager import McpManager
from tools.builtin import DocTool, default_tools
from tools.registry import ToolRegistry

if TYPE_CHECKING:
    from config.settings import Settings


def parse_tool_allowlist(raw: str) -> tuple[str, ...]:
    return tuple(part.strip() for part in raw.split(",") if part.strip())


def tool_allowed(name: str, allowlist: Sequence[str]) -> bool:
    return any(name.startswith(prefix) for prefix in allowlist)


def build_run_tools(
    settings: Settings,
    *,
    doc_tool: DocTool | None = None,
    mcp_manager: McpManager | None = None,
) -> ToolRegistry:
    registry = default_tools(doc_tool=doc_tool)
    allowlist = parse_tool_allowlist(settings.tool_allowlist)
    if mcp_manager is not None:
        mcp_manager.register_tools(registry, allow=lambda name: tool_allowed(name, allowlist))
    register_browser_tools(registry, settings, allow=lambda name: tool_allowed(name, allowlist))
    return registry
