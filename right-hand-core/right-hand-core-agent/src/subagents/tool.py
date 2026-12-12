"""The run_subagent tool that delegates one generation to the subagent runner."""

from __future__ import annotations

from collections.abc import Mapping, Sequence
from typing import Any

from tools.registry import Tool

from .runner import NamedTool, ParentContext, SubagentRunner


def run_subagent_tool(
    runner: SubagentRunner,
    *,
    parent: ParentContext | None = None,
    tools: Sequence[NamedTool] = (),
) -> Tool:
    context = ParentContext(session_id="run_subagent") if parent is None else parent

    def handler(args: Mapping[str, Any]) -> dict[str, Any]:
        task_prompt = args.get("prompt")
        if not isinstance(task_prompt, str) or not task_prompt.strip():
            raise ValueError("tool_invalid_args: run_subagent.prompt")
        result = runner.run_subagent(context, task_prompt, tools)
        return {"subagent": result.text, "depth": result.depth}

    return Tool(
        name="run_subagent",
        description=(
            "Delegate a focused subtask to a child agent and return its written answer."
        ),
        handler=handler,
        parameters={
            "type": "object",
            "properties": {
                "prompt": {
                    "type": "string",
                    "minLength": 1,
                    "description": "Self-contained instructions for the child agent.",
                }
            },
            "required": ["prompt"],
            "additionalProperties": False,
        },
    )
