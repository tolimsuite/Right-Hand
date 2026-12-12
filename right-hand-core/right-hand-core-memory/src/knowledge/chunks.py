"""Knowledge chunk records plus document cleaning and semantic-boundary slicing."""

from __future__ import annotations

import re
from dataclasses import dataclass

from knowledge.errors import KnowledgeMediaTypeError

DEFAULT_CHUNK_CHARS = 800
DEFAULT_CHUNK_OVERLAP = 120
SUPPORTED_MEDIA_TYPES = frozenset({"text/markdown", "text/plain"})
_TAIL_SNAP_CHARS = 8

_CONTROL_CHARS = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")
_FRONTMATTER = re.compile(r"\A---[ \t]*\n.*?\n---[ \t]*\n", re.DOTALL)
_HTML_COMMENT = re.compile(r"<!--.*?-->", re.DOTALL)
_IMAGE_ONLY_LINE = re.compile(r"^[ \t]*!\[[^\]]*\]\([^)]*\)[ \t]*$", re.MULTILINE)
_TRAILING_SPACES = re.compile(r"[ \t]+$", re.MULTILINE)
_BLANK_RUN = re.compile(r"\n{3,}")
_PARAGRAPH_BREAK = re.compile(r"\n{2,}")
_SENTENCE_BREAK = re.compile(r"(?<=[.!?])\s+|(?<=[。！？；])")
_WHITESPACE = re.compile(r"\s")


@dataclass(frozen=True, slots=True)
class KnowledgeChunk:
    path: str
    index: int
    title: str
    revision: int
    content: str
    vector: tuple[float, ...] | None = None

    @property
    def chunk_id(self) -> str:
        return f"{self.path}#chunk-{self.index:03d}"

    @property
    def reference(self) -> str:
        return f"knowledge://{self.chunk_id}"


def normalize_media_type(raw: str) -> str:
    media_type = raw.split(";", 1)[0].strip().lower()
    if media_type not in SUPPORTED_MEDIA_TYPES:
        raise KnowledgeMediaTypeError(
            f"unsupported knowledge media type {raw!r}: expected text/markdown or text/plain"
        )
    return media_type


def clean_content(content: str, *, markdown: bool) -> str:
    text = content.replace("\r\n", "\n").replace("\r", "\n")
    text = _CONTROL_CHARS.sub("", text)
    if markdown:
        text = _FRONTMATTER.sub("", text)
        text = _HTML_COMMENT.sub("", text)
        text = _IMAGE_ONLY_LINE.sub("", text)
    text = _TRAILING_SPACES.sub("", text)
    text = _BLANK_RUN.sub("\n\n", text)
    return text.strip()


def chunk_content(
    content: str,
    *,
    max_chars: int = DEFAULT_CHUNK_CHARS,
    overlap: int = DEFAULT_CHUNK_OVERLAP,
) -> tuple[str, ...]:
    if max_chars < 2:
        raise ValueError(f"chunk size must be at least 2 characters: {max_chars}")
    if not 0 <= overlap <= max_chars - 2:
        raise ValueError(f"chunk overlap must be between 0 and {max_chars - 2}: {overlap}")
    text = content.strip()
    if not text:
        return ()
    segment_limit = max_chars - overlap - 1
    chunks: list[str] = []
    current = ""
    for segment in _segments(text, segment_limit):
        candidate = f"{current}\n{segment}" if current else segment
        if len(candidate) <= max_chars:
            current = candidate
            continue
        if current:
            chunks.append(current)
        tail = _tail(current, overlap)
        current = f"{tail}\n{segment}" if tail else segment
    if current:
        chunks.append(current)
    return tuple(chunks)


def _segments(text: str, limit: int) -> list[str]:
    segments: list[str] = []
    for block in _PARAGRAPH_BREAK.split(text):
        _collect(segments, block, limit)
    return segments


def _collect(segments: list[str], block: str, limit: int) -> None:
    block = block.strip()
    if not block:
        return
    if len(block) <= limit:
        segments.append(block)
        return
    if "\n" in block:
        for line in block.split("\n"):
            _collect(segments, line, limit)
        return
    for sentence in _SENTENCE_BREAK.split(block):
        sentence = sentence.strip()
        if not sentence:
            continue
        if len(sentence) <= limit:
            segments.append(sentence)
        else:
            segments.extend(_hard_split(sentence, limit))


def _hard_split(text: str, limit: int) -> list[str]:
    pieces: list[str] = []
    while len(text) > limit:
        cut = _previous_boundary(text, limit)
        pieces.append(text[:cut].rstrip())
        text = text[cut:].lstrip()
    if text:
        pieces.append(text)
    return [piece for piece in pieces if piece]


def _previous_boundary(text: str, limit: int) -> int:
    window = text[: limit + 1]
    for separator in ("\n", " "):
        cut = window.rfind(separator)
        if cut >= limit // 2:
            return cut + 1
    return limit


def _tail(text: str, overlap: int) -> str:
    if overlap == 0 or not text:
        return ""
    start = max(0, len(text) - overlap)
    if start == 0:
        return text
    boundary = _WHITESPACE.search(text, start)
    if boundary is not None and boundary.end() <= start + _TAIL_SNAP_CHARS:
        return text[boundary.end():]
    return text[start:]
