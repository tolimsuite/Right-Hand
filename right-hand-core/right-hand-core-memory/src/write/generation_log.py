"""Append-only JSONL generation log for prompt, model, and output audit trails."""

import json
from collections.abc import Mapping
from datetime import UTC, datetime
from pathlib import Path

GENERATION_LOG_NAME = "generations.jsonl"
_STAMP_FIELD = "at"


def log_path(directory: str | Path) -> Path:
    return Path(directory) / GENERATION_LOG_NAME


def append(path: str | Path, entry: Mapping[str, object], *, at: datetime | None = None) -> dict[str, object]:
    if _STAMP_FIELD in entry:
        raise ValueError(f"generation log owns the {_STAMP_FIELD!r} field")
    stamp = datetime.now(UTC) if at is None else at
    if stamp.tzinfo is None:
        raise ValueError(f"generation log requires a timezone-aware timestamp: {at!r}")
    row = {**entry, _STAMP_FIELD: stamp.astimezone(UTC).isoformat()}
    target = Path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    with open(target, "a", encoding="utf-8") as stream:
        stream.write(json.dumps(row, ensure_ascii=False, sort_keys=True) + "\n")
    return row


def query(
    path: str | Path,
    *,
    session_id: str | None = None,
    prompt_name: str | None = None,
    limit: int | None = None,
) -> list[dict[str, object]]:
    if limit is not None and limit < 0:
        raise ValueError(f"limit must not be negative: {limit}")
    target = Path(path)
    if not target.is_file():
        return []
    rows = _parse(target)
    if session_id is not None:
        rows = [row for row in rows if row.get("session_id") == session_id]
    if prompt_name is not None:
        rows = [row for row in rows if row.get("prompt_name") == prompt_name]
    if limit is not None:
        rows = rows[-limit:] if limit else []
    return rows


def _parse(path: Path) -> list[dict[str, object]]:
    lines = path.read_text(encoding="utf-8").splitlines()
    rows: list[dict[str, object]] = []
    for index, line in enumerate(lines):
        if not line.strip():
            continue
        try:
            row = json.loads(line)
        except json.JSONDecodeError as error:
            # A torn tail line is what a crash mid-append leaves behind; earlier lines are intact.
            if index == len(lines) - 1:
                break
            raise ValueError(f"corrupt generation log {path} line {index + 1}") from error
        if not isinstance(row, dict):
            raise ValueError(f"invalid generation log row in {path} line {index + 1}")
        rows.append(row)
    return rows
