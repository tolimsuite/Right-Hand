"""Graph helper merging drained steering notes into the run prompt."""

from __future__ import annotations

from collections.abc import Mapping, Sequence
from typing import Any

from steering.queue import SteerNote

STEER_NOTES_KEY = "steer_notes"


def apply_steering(state: Mapping[str, Any]) -> dict[str, str]:
    notes = _note_texts(state.get(STEER_NOTES_KEY))
    if not notes:
        return {}
    prompt = state.get("prompt")
    if not isinstance(prompt, str) or not prompt.strip():
        raise ValueError("steer_missing_prompt")
    directive = "\n".join(f"- {note}" for note in notes)
    return {"prompt": "\n\n".join([prompt, f"# Steering\n{directive}"])}


def _note_texts(raw: Any) -> tuple[str, ...]:
    if raw is None:
        return ()
    if isinstance(raw, str):
        candidates: Sequence[Any] = [raw]
    elif isinstance(raw, Sequence):
        candidates = raw
    else:
        raise ValueError(f"steer_invalid_notes: {raw!r}")
    notes: list[str] = []
    for candidate in candidates:
        if isinstance(candidate, SteerNote):
            text = candidate.text
        elif isinstance(candidate, str):
            text = candidate
        else:
            raise ValueError(f"steer_invalid_note: {candidate!r}")
        if text.strip():
            notes.append(text.strip())
    return tuple(notes)
