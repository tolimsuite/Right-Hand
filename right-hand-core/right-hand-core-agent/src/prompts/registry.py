"""Versioned prompt documents parsed from frontmatter plus a Markdown body."""

from __future__ import annotations

import re
from dataclasses import dataclass
from pathlib import Path

PROMPTS_DIR = Path(__file__).resolve().parent / "library"

_FILENAME = re.compile(r"^(?P<name>[a-z][a-z0-9_.-]*)@(?P<version>\d+)\.md$")
_NAME = re.compile(r"^[a-z][a-z0-9_.-]*$")


@dataclass(frozen=True, slots=True)
class Prompt:
    name: str
    version: int
    description: str
    body: str


class PromptRegistry:
    def __init__(self, directory: Path | None = None) -> None:
        self._root = PROMPTS_DIR if directory is None else Path(directory)

    def list(self) -> tuple[Prompt, ...]:
        prompts = [
            _parse(path)
            for path in sorted(self._root.glob("*.md"))
            if _FILENAME.match(path.name)
        ]
        return tuple(sorted(prompts, key=lambda prompt: (prompt.name, prompt.version)))

    def get(self, name: str, version: int | None = None) -> Prompt:
        matches = [
            prompt
            for prompt in self.list()
            if prompt.name == name and (version is None or prompt.version == version)
        ]
        if not matches:
            requested = name if version is None else f"{name}@{version}"
            raise LookupError(f"prompt_not_found: {requested}")
        return max(matches, key=lambda prompt: prompt.version)

    def put(self, name: str, version: int, body: str, *, description: str = "") -> Prompt:
        if not isinstance(name, str) or not _NAME.match(name):
            raise ValueError(f"prompt_invalid_name: {name!r}")
        if isinstance(version, bool) or not isinstance(version, int) or version < 1:
            raise ValueError(f"prompt_invalid_version: {version!r}")
        if not isinstance(body, str) or not body.strip():
            raise ValueError(f"prompt_empty_body: {name}@{version}")
        if not isinstance(description, str) or "\n" in description:
            raise ValueError("prompt_invalid_frontmatter: description")
        self._root.mkdir(parents=True, exist_ok=True)
        document = (
            "---\n"
            f"name: {name}\n"
            f'version: "{version}"\n'
            f"description: {description.strip()}\n"
            "---\n\n"
            f"{body.strip()}\n"
        )
        (self._root / f"{name}@{version}.md").write_text(document, encoding="utf-8")
        return self.get(name, version)


def select_prompt(name: str, version: int | None = None, *, directory: Path | None = None) -> Prompt:
    return PromptRegistry(directory).get(name, version)


def _parse(path: Path) -> Prompt:
    match = _FILENAME.match(path.name)
    if match is None:
        raise ValueError(f"prompt_invalid_frontmatter: {path.name}")
    header, body = _split_frontmatter(path)
    name = header.get("name")
    raw_version = header.get("version")
    if name != match.group("name") or raw_version is None:
        raise ValueError(f"prompt_invalid_frontmatter: {path.name}")
    try:
        version = int(raw_version)
    except ValueError as exception:
        raise ValueError(f"prompt_invalid_frontmatter: {path.name}") from exception
    if version != int(match.group("version")):
        raise ValueError(f"prompt_invalid_frontmatter: {path.name}")
    if not body:
        raise ValueError(f"prompt_empty_body: {path.name}")
    return Prompt(
        name=name,
        version=version,
        description=header.get("description", ""),
        body=body,
    )


def _split_frontmatter(path: Path) -> tuple[dict[str, str], str]:
    lines = path.read_text(encoding="utf-8").splitlines()
    if not lines or lines[0].strip() != "---":
        raise ValueError(f"prompt_invalid_frontmatter: {path.name}")
    closing = next((index for index in range(1, len(lines)) if lines[index].strip() == "---"), None)
    if closing is None:
        raise ValueError(f"prompt_invalid_frontmatter: {path.name}")
    header: dict[str, str] = {}
    for line in lines[1:closing]:
        if not line.strip():
            continue
        key, separator, value = line.partition(":")
        if not separator or not key.strip():
            raise ValueError(f"prompt_invalid_frontmatter: {path.name}")
        header[key.strip()] = value.strip().strip('"').strip("'")
    body = "\n".join(lines[closing + 1 :]).strip()
    return header, body
