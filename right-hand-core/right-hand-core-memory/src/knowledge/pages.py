"""Knowledge page records, canonical path normalization, and Markdown heading and wikilink parsing."""

from __future__ import annotations

import re
from dataclasses import dataclass
from datetime import datetime

from knowledge.errors import KnowledgePathError

_HEADING_PATTERN = re.compile(r"^[ \t]{0,3}#{1,6}[ \t]+(?P<title>\S.*?)[ \t]*#*[ \t]*$", re.MULTILINE)
_WIKILINK_PATTERN = re.compile(r"\[\[(?P<target>[^\[\]\n]+)\]\]")
_WHITESPACE_PATTERN = re.compile(r"\s+")


@dataclass(frozen=True, slots=True)
class KnowledgePage:
    path: str
    title: str
    content: str
    revision: int
    updated_at: datetime


def normalize_path(raw: str) -> str:
    segments: list[str] = []
    for part in raw.replace("\\", "/").split("/"):
        segment = _WHITESPACE_PATTERN.sub("-", part.strip().lower()).strip("-")
        if not segment:
            continue
        if segment in {".", ".."}:
            raise KnowledgePathError(f"knowledge page path must not contain relative segment {segment!r}: {raw!r}")
        segments.append(segment)
    if not segments:
        raise KnowledgePathError(f"knowledge page path must not be empty: {raw!r}")
    return "/".join(segments)


def derive_title(content: str, path: str) -> str:
    heading = _HEADING_PATTERN.search(content)
    if heading is not None:
        return heading.group("title").strip()
    return path.rsplit("/", 1)[-1].replace("-", " ")


def extract_links(content: str) -> tuple[str, ...]:
    targets: set[str] = set()
    for match in _WIKILINK_PATTERN.finditer(content):
        target = match.group("target").split("|", 1)[0].split("#", 1)[0].strip()
        if not target:
            raise KnowledgePathError(f"wikilink target must not be empty: {match.group(0)!r}")
        targets.add(normalize_path(target))
    return tuple(sorted(targets))
