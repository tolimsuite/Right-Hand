"""Assembly of the per-run tool registry from built-ins, MCP servers, the browser, and agent tools."""

from __future__ import annotations

import asyncio
from collections.abc import Callable, Sequence
from typing import TYPE_CHECKING

from browser.tools import register_browser_tools
from llm.chat import complete
from mcp.manager import McpManager
from subagents.runner import InlineSubagentRunner
from subagents.tool import run_subagent_tool
from teams.tool import team_dispatch_tool
from tools.builtin import DocTool, default_tools
from tools.registry import ToolRegistry, parse_name_prefixes

if TYPE_CHECKING:
    from config.settings import Settings

ChatGenerator = Callable[[str], str]


def parse_tool_allowlist(raw: str) -> tuple[str, ...]:
    return parse_name_prefixes(raw)


def tool_allowed(name: str, allowlist: Sequence[str]) -> bool:
    return any(name.startswith(prefix) for prefix in allowlist)


def build_run_tools(
    settings: Settings,
    *,
    doc_tool: DocTool | None = None,
    mcp_manager: McpManager | None = None,
    generate: ChatGenerator | None = None,
    extra_tools: Sequence[Tool] = (),
) -> ToolRegistry:
    registry = default_tools(doc_tool=doc_tool)
    for tool in extra_tools:
        registry.register(tool)
    allowlist = parse_tool_allowlist(settings.tool_allowlist)
    if mcp_manager is not None:
        mcp_manager.register_tools(registry, allow=lambda name: tool_allowed(name, allowlist))
    register_browser_tools(registry, settings, allow=lambda name: tool_allowed(name, allowlist))
    agent_generate = generate if generate is not None else _default_generate(settings)
    # Subagents and team members share the run registry so their declared tools resolve at call time.
    subagent_runner = InlineSubagentRunner(
        agent_generate, tools=registry, allowlist=settings.tool_allowlist
    )
    if settings.subagent_enabled:
        registry.register(run_subagent_tool(subagent_runner))
    if settings.team_dispatch_enabled:
        registry.register(team_dispatch_tool(subagent_runner))
    return registry


def _default_generate(settings: Settings) -> ChatGenerator:
    def generate(prompt: str) -> str:
        # Tool handlers run on worker threads, so asyncio.run has no serving loop to collide with.
        text, _prompt_tokens, _completion_tokens = asyncio.run(complete(prompt, settings))
        return text

    return generate
