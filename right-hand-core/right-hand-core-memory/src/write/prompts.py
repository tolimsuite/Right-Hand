"""File-backed prompt registry: name@version Markdown files under the memory directory."""

import os
import re
import tempfile
from dataclasses import dataclass
from pathlib import Path

PROMPTS_DIRECTORY = "prompts"
_NAME_PATTERN = re.compile(r"^[a-z0-9][a-z0-9._-]{0,63}$")
_FILE_PATTERN = re.compile(r"^(?P<name>[a-z0-9][a-z0-9._-]*)@(?P<version>\d+)\.md$")


@dataclass(frozen=True, slots=True)
class PromptRecord:
    name: str
    version: int
    content: str
    path: Path


class PromptRegistry:
    __slots__ = ("_directory",)

    def __init__(self, directory: str | Path) -> None:
        self._directory = Path(directory) / PROMPTS_DIRECTORY

    @property
    def directory(self) -> Path:
        return self._directory

    def list(self) -> list[PromptRecord]:
        records: list[PromptRecord] = []
        if not self._directory.is_dir():
            return records
        for path in sorted(self._directory.iterdir()):
            match = _FILE_PATTERN.match(path.name)
            if match is None or not path.is_file():
                continue
            records.append(
                PromptRecord(
                    name=match.group("name"),
                    version=int(match.group("version")),
                    content=path.read_text(encoding="utf-8"),
                    path=path,
                )
            )
        return records

    def get(self, name: str, version: int | None = None) -> PromptRecord:
        self._validate_name(name)
        if version is not None and version < 1:
            raise ValueError(f"prompt version must be at least 1: {version}")
        candidates = [record for record in self.list() if record.name == name]
        if version is not None:
            candidates = [record for record in candidates if record.version == version]
        elif candidates:
            latest = max(candidates, key=lambda record: record.version)
            candidates = [latest]
        if not candidates:
            suffix = "" if version is None else f"@{version}"
            raise KeyError(f"prompt not found: {name}{suffix}")
        return candidates[0]

    def put(self, name: str, version: int, content: str) -> PromptRecord:
        self._validate_name(name)
        if version < 1:
            raise ValueError(f"prompt version must be at least 1: {version}")
        if not isinstance(content, str) or not content.strip():
            raise ValueError("prompt content must be non-empty text")
        self._directory.mkdir(parents=True, exist_ok=True)
        target = self._directory / f"{name}@{version}.md"
        handle, temporary = tempfile.mkstemp(dir=self._directory, prefix=f".{name}@{version}-", suffix=".tmp")
        try:
            with os.fdopen(handle, "w", encoding="utf-8") as stream:
                stream.write(content)
            os.replace(temporary, target)
        finally:
            if os.path.exists(temporary):
                os.unlink(temporary)
        return PromptRecord(name=name, version=version, content=content, path=target)

    @staticmethod
    def _validate_name(name: str) -> None:
        if not _NAME_PATTERN.match(name):
            raise ValueError(f"invalid prompt name: {name!r}")
