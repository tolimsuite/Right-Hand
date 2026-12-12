"""The team_dispatch tool that runs named team members as subagents and aggregates results."""

from __future__ import annotations

from collections.abc import Mapping, Sequence
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import Any

from subagents.runner import ParentContext, SubagentRunner
from tools.registry import Tool

from .bus import A2ABus, A2AMessage
from .definition import Team, TeamMember, load_team


def team_dispatch(
    team: Team,
    task: str,
    runner: SubagentRunner,
    *,
    parent: ParentContext | None = None,
    parallel: bool = False,
) -> dict[str, Any]:
    context = ParentContext(session_id="team_dispatch") if parent is None else parent
    bus = A2ABus(members=(member.name for member in team.members))
    results = (
        _run_parallel(team, task, runner, context)
        if parallel
        else _run_serial(team, task, runner, context, bus)
    )
    return {
        "team": team.name,
        "parallel": parallel,
        "results": [
            {"member": member.name, "text": results[member.name]} for member in team.members
        ],
        "summary": "\n\n".join(f"## {member.name}\n{results[member.name]}" for member in team.members),
    }


def _run_serial(
    team: Team,
    task: str,
    runner: SubagentRunner,
    context: ParentContext,
    bus: A2ABus,
) -> dict[str, str]:
    results: dict[str, str] = {}
    for member in team.members:
        text = runner.run_subagent(
            context, _member_prompt(team, member, task, bus.drain(member.name))
        ).text
        results[member.name] = text
        for delegate in member.delegates:
            bus.send(member.name, delegate, text)
    return results


def _run_parallel(
    team: Team, task: str, runner: SubagentRunner, context: ParentContext
) -> dict[str, str]:
    def run_member(member: TeamMember) -> str:
        # Members run concurrently, so each one records into its own transcript at the same depth.
        member_context = ParentContext(session_id=context.session_id, depth=context.depth)
        return runner.run_subagent(member_context, _member_prompt(team, member, task, ())).text

    with ThreadPoolExecutor(max_workers=len(team.members)) as pool:
        texts = list(pool.map(run_member, team.members))
    return {member.name: text for member, text in zip(team.members, texts)}


def _member_prompt(
    team: Team, member: TeamMember, task: str, inbox: Sequence[A2AMessage]
) -> str:
    sections = [
        f"# Team {team.name}",
        f"You are the {member.name} member. {member.role}",
        f"# Task\n{task}",
    ]
    if inbox:
        messages = "\n".join(f"- {message.sender}: {message.text}" for message in inbox)
        sections.append(f"# Messages from teammates\n{messages}")
    return "\n\n".join(sections)


def team_dispatch_tool(
    runner: SubagentRunner,
    *,
    parent: ParentContext | None = None,
    directory: Path | None = None,
) -> Tool:
    context = ParentContext(session_id="team_dispatch") if parent is None else parent

    def handler(args: Mapping[str, Any]) -> dict[str, Any]:
        team_name = args.get("team")
        task = args.get("task")
        parallel = args.get("parallel", False)
        if not isinstance(team_name, str) or not team_name.strip():
            raise ValueError("tool_invalid_args: team_dispatch.team")
        if not isinstance(task, str) or not task.strip():
            raise ValueError("tool_invalid_args: team_dispatch.task")
        if not isinstance(parallel, bool):
            raise ValueError("tool_invalid_args: team_dispatch.parallel")
        team = load_team(team_name.strip(), directory=directory)
        return team_dispatch(team, task.strip(), runner, parent=context, parallel=parallel)

    return Tool(
        name="team_dispatch",
        description=(
            "Run a named team from the team library: every member answers the task as a child"
            " agent and the member results are aggregated."
        ),
        handler=handler,
        parameters={
            "type": "object",
            "properties": {
                "team": {
                    "type": "string",
                    "minLength": 1,
                    "description": "Team name from the team library, for example creative.",
                },
                "task": {
                    "type": "string",
                    "minLength": 1,
                    "description": "The task every team member works on.",
                },
                "parallel": {
                    "type": "boolean",
                    "description": "Run members concurrently; delegation messages are then skipped.",
                },
            },
            "required": ["team", "task"],
            "additionalProperties": False,
        },
    )
