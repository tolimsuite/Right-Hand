"""Assembly of the per-run tool registry from built-ins, MCP servers, and the browser."""

from __future__ import annotations

from typing import TYPE_CHECKING

from browser.tools import register_browser_tools
from mcp.manager import McpManager
from tools.builtin import DocTool, default_tools
from tools.registry import ToolRegistry

if TYPE_CHECKING:
    from config.settings import Settings


def build_run_tools(
    settings: Settings,
    *,
    doc_tool: DocTool | None = None,
    mcp_manager: McpManager | None = None,
) -> ToolRegistry:
    registry = default_tools(doc_tool=doc_tool)
    if mcp_manager is not None:
        mcp_manager.register_tools(registry)
    register_browser_tools(registry, settings)
    return registry
