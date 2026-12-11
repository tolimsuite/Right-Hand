"""Filesystem skill store with enable/disable state and scope listing."""

from __future__ import annotations

import re
from pathlib import Path

from skills.loader import SKILLS_DIR, Skill, list_skills, load_skill

_NAME = re.compile(r"^[a-z][a-z0-9_.-]*$")


class SkillStore:
    def __init__(self, directory: Path | None = None) -> None:
        self._root = SKILLS_DIR if directory is None else Path(directory)
        self._disabled: set[tuple[str, int]] = set()

    def list(self, *, scope: str | None = None, include_disabled: bool = False) -> tuple[Skill, ...]:
        skills = list_skills(self._root)
        return tuple(
            skill
            for skill in skills
            if (scope is None or skill.scope == scope)
            and (include_disabled or (skill.name, skill.version) not in self._disabled)
        )

    def get(self, name: str, version: int | None = None, *, include_disabled: bool = False) -> Skill:
        skill = load_skill(name, version, directory=self._root)
        if not include_disabled and (skill.name, skill.version) in self._disabled:
            raise LookupError(f"skill_disabled: {skill.name}@{skill.version}")
        return skill

    def put(
        self,
        name: str,
        version: int,
        body: str,
        *,
        description: str = "",
        scope: str = "global",
    ) -> Skill:
        if not isinstance(name, str) or not _NAME.match(name):
            raise ValueError(f"skill_invalid_name: {name!r}")
        if isinstance(version, bool) or not isinstance(version, int) or version < 1:
            raise ValueError(f"skill_invalid_version: {version!r}")
        if not isinstance(body, str) or not body.strip():
            raise ValueError(f"skill_empty_body: {name}@{version}")
        for field_name, value in (("description", description), ("scope", scope)):
            if not isinstance(value, str) or "\n" in value:
                raise ValueError(f"skill_invalid_frontmatter: {field_name}")
        scope_value = scope.strip() or "global"
        self._root.mkdir(parents=True, exist_ok=True)
        document = (
            "---\n"
            f"name: {name}\n"
            f'version: "{version}"\n'
            f"description: {description.strip()}\n"
            f"scope: {scope_value}\n"
            "---\n\n"
            f"{body.strip()}\n"
        )
        (self._root / f"{name}@{version}.md").write_text(document, encoding="utf-8")
        self._disabled.discard((name, version))
        return load_skill(name, version, directory=self._root)

    def enable(self, name: str, version: int) -> Skill:
        skill = load_skill(name, version, directory=self._root)
        self._disabled.discard((skill.name, skill.version))
        return skill

    def disable(self, name: str, version: int) -> Skill:
        skill = load_skill(name, version, directory=self._root)
        self._disabled.add((skill.name, skill.version))
        return skill

    def scopes(self) -> tuple[str, ...]:
        return tuple(sorted({skill.scope for skill in list_skills(self._root)}))
