"""Session memory document with compare-and-set revisions persisted through the durable store."""

from __future__ import annotations

from datetime import datetime
from typing import TYPE_CHECKING

if TYPE_CHECKING:
    from write.persistence import MemoryStore


def read(
    session_id: str,
    *,
    store: MemoryStore,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> tuple[str, int]:
    return store.read_doc(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)


def merge_save(
    session_id: str,
    new_content: str,
    expected_revision: int,
    *,
    store: MemoryStore,
    now: datetime | None = None,
    team_id: str = "*",
    agent_id: str = "*",
    user_id: str = "*",
) -> int:
    if not isinstance(new_content, str):
        raise ValueError(f"memory document content must be text: {type(new_content).__name__}")
    return store.compare_and_set_doc(
        session_id,
        new_content,
        expected_revision,
        now=now,
        team_id=team_id,
        agent_id=agent_id,
        user_id=user_id,
    )
