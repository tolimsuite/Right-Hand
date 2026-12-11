"""Team documents loaded from `library/<team>.json` with acyclic delegation."""

from __future__ import annotations

import json
from dataclasses import dataclass
from pathlib import Path

TEAMS_DIR = Path(__file__).resolve().parent / "library"


@dataclass(frozen=True, slots=True)
class TeamMember:
    name: str
    role: str
    delegates: tuple[str, ...] = ()
    tools: tuple[str, ...] = ()
    skills: tuple[str, ...] = ()


@dataclass(frozen=True, slots=True)
class Team:
    name: str
    description: str
    members: tuple[TeamMember, ...]

    def member(self, name: str) -> TeamMember:
        for member in self.members:
            if member.name == name:
                return member
        raise LookupError(f"team_unknown_member: {name}")


def list_teams(*, directory: Path | None = None) -> tuple[Team, ...]:
    root = TEAMS_DIR if directory is None else Path(directory)
    teams = [load_team(path.stem, directory=root) for path in sorted(root.glob("*.json"))]
    return tuple(sorted(teams, key=lambda team: team.name))


def load_team(name: str, *, directory: Path | None = None) -> Team:
    root = TEAMS_DIR if directory is None else Path(directory)
    path = root / f"{name}.json"
    if not path.is_file():
        raise LookupError(f"team_not_found: {name}")
    return _parse(name, path)


def _parse(name: str, path: Path) -> Team:
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exception:
        raise ValueError(f"team_invalid_definition: {name}: invalid json") from exception
    if not isinstance(payload, dict):
        raise ValueError(f"team_invalid_definition: {name}: document must be an object")
    if payload.get("name") != name:
        raise ValueError(f"team_invalid_definition: {name}: name must match the file name")
    description = payload.get("description")
    if not isinstance(description, str) or not description.strip():
        raise ValueError(f"team_invalid_definition: {name}: description must be a non-empty string")
    raw_members = payload.get("members")
    if not isinstance(raw_members, list) or not raw_members:
        raise ValueError(f"team_invalid_definition: {name}: members must be a non-empty list")
    members = tuple(_member(name, raw) for raw in raw_members)
    _reject_duplicate_members(name, members)
    _reject_unknown_delegates(name, members)
    _reject_delegation_cycles(name, members)
    return Team(name=name, description=description.strip(), members=members)


def _member(team_name: str, raw: object) -> TeamMember:
    if not isinstance(raw, dict):
        raise ValueError(f"team_invalid_definition: {team_name}: member must be an object")
    member_name = raw.get("name")
    role = raw.get("role")
    if not isinstance(member_name, str) or not member_name.strip():
        raise ValueError(f"team_invalid_definition: {team_name}: member name must be a non-empty string")
    if not isinstance(role, str) or not role.strip():
        raise ValueError(f"team_invalid_definition: {team_name}: member role must be a non-empty string")
    return TeamMember(
        name=member_name.strip(),
        role=role.strip(),
        delegates=_string_list(team_name, member_name, raw.get("delegates", []), "delegates"),
        tools=_string_list(team_name, member_name, raw.get("tools", []), "tools"),
        skills=_string_list(team_name, member_name, raw.get("skills", []), "skills"),
    )


def _string_list(team_name: str, member_name: str, raw: object, field_name: str) -> tuple[str, ...]:
    if not isinstance(raw, list):
        raise ValueError(
            f"team_invalid_definition: {team_name}: member {member_name}: {field_name} must be a list"
        )
    values: list[str] = []
    for item in raw:
        if not isinstance(item, str) or not item.strip():
            raise ValueError(
                f"team_invalid_definition: {team_name}: member {member_name}: "
                f"{field_name} entries must be non-empty strings"
            )
        values.append(item.strip())
    return tuple(values)


def _reject_duplicate_members(team_name: str, members: tuple[TeamMember, ...]) -> None:
    seen: set[str] = set()
    for member in members:
        if member.name in seen:
            raise ValueError(f"team_invalid_definition: {team_name}: duplicate member {member.name}")
        seen.add(member.name)


def _reject_unknown_delegates(team_name: str, members: tuple[TeamMember, ...]) -> None:
    known = {member.name for member in members}
    for member in members:
        for delegate in member.delegates:
            if delegate not in known:
                raise ValueError(
                    f"team_invalid_definition: {team_name}: unknown delegate {member.name} -> {delegate}"
                )


def _reject_delegation_cycles(team_name: str, members: tuple[TeamMember, ...]) -> None:
    edges = {member.name: member.delegates for member in members}
    visiting: list[str] = []
    visited: set[str] = set()

    def visit(node: str) -> None:
        if node in visited:
            return
        if node in visiting:
            cycle = " -> ".join([*visiting[visiting.index(node) :], node])
            raise ValueError(f"team_invalid_definition: {team_name}: delegation cycle {cycle}")
        visiting.append(node)
        for target in edges[node]:
            visit(target)
        visiting.pop()
        visited.add(node)

    for member_name in edges:
        visit(member_name)
