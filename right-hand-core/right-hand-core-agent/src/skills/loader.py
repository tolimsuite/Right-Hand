"""Loader for versioned Markdown skills: frontmatter metadata plus a prompt body."""

from __future__ import annotations

import re
from dataclasses import dataclass
from pathlib import Path

SKILLS_DIR = Path(__file__).resolve().parent / "library"
DEFAULT_SKILL_NAME = "storyboard"
DEFAULT_SKILL_VERSION = 1

_FILENAME = re.compile(r"^(?P<name>[a-z][a-z0-9_.-]*)@(?P<version>\d+)\.md$")


@dataclass(frozen=True, slots=True)
class Skill:
    name: str
    version: int
    description: str
    body: str
    scope: str = "global"


def list_skills(directory: Path | None = None) -> tuple[Skill, ...]:
    root = SKILLS_DIR if directory is None else Path(directory)
    skills = [_parse(path) for path in sorted(root.glob("*.md")) if _FILENAME.match(path.name)]
    return tuple(sorted(skills, key=lambda skill: (skill.name, skill.version)))


def load_skill(name: str, version: int | None = None, *, directory: Path | None = None) -> Skill:
    matches = [
        skill
        for skill in list_skills(directory)
        if skill.name == name and (version is None or skill.version == version)
    ]
    if not matches:
        requested = name if version is None else f"{name}@{version}"
        raise LookupError(f"skill_not_found: {requested}")
    return max(matches, key=lambda skill: skill.version)


def _parse(path: Path) -> Skill:
    match = _FILENAME.match(path.name)
    if match is None:
        raise ValueError(f"skill_invalid_frontmatter: {path.name}")
    header, body = _split_frontmatter(path)
    name = header.get("name")
    raw_version = header.get("version")
    if raw_version is None:
        raise ValueError(f"skill_invalid_frontmatter: {path.name}")
    try:
        version = int(raw_version)
    except ValueError as exception:
        raise ValueError(f"skill_invalid_frontmatter: {path.name}") from exception
    if name != match.group("name") or version != int(match.group("version")):
        raise ValueError(f"skill_invalid_frontmatter: {path.name}")
    if not body:
        raise ValueError(f"skill_empty_body: {path.name}")
    return Skill(
        name=name,
        version=version,
        description=header.get("description", ""),
        body=body,
        scope=header.get("scope", "global"),
    )


def _split_frontmatter(path: Path) -> tuple[dict[str, str], str]:
    lines = path.read_text(encoding="utf-8").splitlines()
    if not lines or lines[0].strip() != "---":
        raise ValueError(f"skill_invalid_frontmatter: {path.name}")
    closing = next((index for index in range(1, len(lines)) if lines[index].strip() == "---"), None)
    if closing is None:
        raise ValueError(f"skill_invalid_frontmatter: {path.name}")
    header: dict[str, str] = {}
    for line in lines[1:closing]:
        if not line.strip():
            continue
        key, separator, value = line.partition(":")
        if not separator or not key.strip():
            raise ValueError(f"skill_invalid_frontmatter: {path.name}")
        header[key.strip()] = value.strip().strip('"').strip("'")
    body = "\n".join(lines[closing + 1 :]).strip()
    return header, body
