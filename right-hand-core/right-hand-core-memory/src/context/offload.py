"""Deterministic budget compaction for long external tool output with a caller-replaceable retention score."""

from __future__ import annotations

import re
from collections.abc import Sequence
from dataclasses import dataclass, replace

DEFAULT_BUDGET_CHARS = 4000
MIN_BUDGET_CHARS = 160
HEAD_LINES = 12
TAIL_LINES = 12
ELLIPSIS = "…"

_SEPARATORS = re.compile(r"[=\-_*~#.·\s/]+")
_WHITESPACE = re.compile(r"\s+")


@dataclass(frozen=True, slots=True)
class OffloadResult:
    content: str
    original_chars: int
    compacted_chars: int
    truncated: bool
    score: int

    def __post_init__(self) -> None:
        if isinstance(self.score, bool) or not isinstance(self.score, int) or not 0 <= self.score <= 10:
            raise ValueError(f"offload score must be an integer between 0 and 10: {self.score!r}")

    def with_score(self, score: int) -> "OffloadResult":
        return replace(self, score=score)


def compact(text: str, *, budget_chars: int = DEFAULT_BUDGET_CHARS) -> OffloadResult:
    _require_budget(budget_chars)
    if not isinstance(text, str):
        raise TypeError(f"text must be a string: {type(text).__name__}")
    original_chars = len(text)
    if original_chars <= budget_chars:
        return OffloadResult(
            content=text,
            original_chars=original_chars,
            compacted_chars=original_chars,
            truncated=False,
            score=10,
        )
    lines = text.splitlines()
    selected = _signal_lines(lines)
    content = _assemble(selected, len(lines), budget_chars)
    return OffloadResult(
        content=content,
        original_chars=original_chars,
        compacted_chars=len(content),
        truncated=True,
        score=round(10 * len(content) / original_chars),
    )


def _require_budget(budget_chars: int) -> None:
    if isinstance(budget_chars, bool) or not isinstance(budget_chars, int):
        raise ValueError(f"budget_chars must be an integer: {budget_chars!r}")
    if budget_chars < MIN_BUDGET_CHARS:
        raise ValueError(f"budget_chars must be at least {MIN_BUDGET_CHARS}: {budget_chars}")


def _signal_lines(lines: Sequence[str]) -> list[str]:
    selected: list[str] = []
    seen: set[str] = set()
    for line in lines:
        stripped = line.strip()
        if not stripped or _SEPARATORS.fullmatch(stripped):
            continue
        key = _WHITESPACE.sub(" ", stripped)
        if key in seen:
            continue
        seen.add(key)
        selected.append(line.rstrip())
    return selected


def _assemble(selected: list[str], line_count: int, budget_chars: int) -> str:
    if not selected:
        return _marker(line_count)
    if len(selected) == 1:
        return _clip_chars(selected[0], budget_chars)
    if len(selected) <= HEAD_LINES + TAIL_LINES:
        head_count = max(1, len(selected) // 2)
        head = selected[:head_count]
        tail = selected[head_count:]
        middle: list[str] = []
    else:
        head = selected[:HEAD_LINES]
        tail = selected[-TAIL_LINES:]
        middle = selected[HEAD_LINES:-TAIL_LINES]
    available = budget_chars - len(_marker(line_count)) - 2
    head_allowance = available * 3 // 5
    head_kept = _fit_lines(head, head_allowance)
    tail_kept = list(reversed(_fit_lines(list(reversed(tail)), available - head_allowance)))
    kept_middle: list[str] = []
    if middle:
        tail_reserve = _joined_length(tail_kept) + (1 if tail_kept else 0)
        middle_budget = available - _joined_length(head_kept) - tail_reserve
        for line in middle:
            if _joined_length([*kept_middle, line]) > middle_budget:
                break
            kept_middle.append(line)
    parts = [*head_kept, *kept_middle]
    omitted = line_count - len(head_kept) - len(kept_middle) - len(tail_kept)
    if omitted:
        parts.append(_marker(omitted))
    parts.extend(tail_kept)
    return "\n".join(parts)


def _fit_lines(lines: Sequence[str], limit: int) -> list[str]:
    kept: list[str] = []
    for line in lines:
        cost = len(line) if not kept else len(line) + 1
        if _joined_length(kept) + cost <= limit:
            kept.append(line)
            continue
        if not kept:
            kept.append(_clip_chars(line, limit))
        break
    return kept


def _joined_length(lines: Sequence[str]) -> int:
    if not lines:
        return 0
    return sum(len(line) for line in lines) + len(lines) - 1


def _clip_chars(text: str, limit: int) -> str:
    if len(text) <= limit:
        return text
    if limit <= len(ELLIPSIS):
        return text[:limit]
    head_chars = (limit - len(ELLIPSIS)) * 2 // 3
    tail_chars = limit - len(ELLIPSIS) - head_chars
    return text[:head_chars] + ELLIPSIS + text[-tail_chars:]


def _marker(count: int) -> str:
    unit = "line" if count == 1 else "lines"
    return f"{ELLIPSIS}[{count} {unit} omitted]"
