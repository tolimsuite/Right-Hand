"""Durable memory store: SQLite tables with append-only JSONL shards for the raw L0 log."""

from __future__ import annotations

import hashlib
import json
import os
import re
import sqlite3
import tempfile
import threading
from collections.abc import Sequence
from dataclasses import dataclass
from datetime import UTC, datetime
from pathlib import Path
from typing import cast

from knowledge.chunk_search import ChunkCorpus
from knowledge.chunks import KnowledgeChunk
from knowledge.corpus import KnowledgeCorpus, KnowledgeCorpusCache
from knowledge.pages import KnowledgePage
from retrieval.corpus import RecallCorpus, RecallCorpusCache
from write.atoms import AtomKind, MemoryAtom
from write.persona import PersonaRecord
from write.scenes import SceneRecord
from write.store import MemoryEntry

SCOPE_DEFAULT = "*"
STORE_CONFLICT_CODE = "20002"
ISOLATION_VIOLATION_CODE = "20003"
DATABASE_NAME = "memory.db"
SHARD_DIRECTORY = "l0"
_SCENE_REBUILT_STATE_KEY = "scene_rebuilt_at"
_KNOWLEDGE_REVISION_KEY = "revision"

_SCHEMA = """
PRAGMA journal_mode=WAL;
CREATE TABLE IF NOT EXISTS l0_entries (
    team_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    seq INTEGER NOT NULL,
    role TEXT NOT NULL,
    message TEXT NOT NULL,
    priority INTEGER NOT NULL,
    at TEXT NOT NULL,
    consumed INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (team_id, agent_id, user_id, session_id, seq)
);
CREATE TABLE IF NOT EXISTS l1_atoms (
    team_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    atom_id TEXT NOT NULL,
    kind TEXT NOT NULL,
    text TEXT NOT NULL,
    priority INTEGER NOT NULL,
    version INTEGER NOT NULL,
    scene_name TEXT NOT NULL,
    source_ids TEXT NOT NULL,
    timestamps TEXT NOT NULL,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    PRIMARY KEY (team_id, agent_id, user_id, session_id, atom_id)
);
CREATE TABLE IF NOT EXISTS scenes (
    team_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    scene_name TEXT NOT NULL,
    path TEXT NOT NULL,
    summary TEXT NOT NULL,
    atom_versions TEXT NOT NULL,
    priority INTEGER NOT NULL,
    version INTEGER NOT NULL,
    updated_at TEXT NOT NULL,
    PRIMARY KEY (team_id, agent_id, user_id, session_id, scene_name)
);
CREATE TABLE IF NOT EXISTS personas (
    team_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    content TEXT NOT NULL,
    version INTEGER NOT NULL,
    source_versions TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    PRIMARY KEY (team_id, agent_id, user_id, session_id)
);
CREATE TABLE IF NOT EXISTS profiles (
    team_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    content TEXT NOT NULL,
    revision INTEGER NOT NULL,
    updated_at TEXT NOT NULL,
    PRIMARY KEY (team_id, agent_id, user_id, session_id)
);
CREATE TABLE IF NOT EXISTS store_state (
    team_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    state_key TEXT NOT NULL,
    state_value TEXT NOT NULL,
    PRIMARY KEY (team_id, agent_id, user_id, session_id, state_key)
);
CREATE TABLE IF NOT EXISTS memory_state (
    team_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    session_id TEXT NOT NULL,
    state_value INTEGER NOT NULL,
    PRIMARY KEY (team_id, agent_id, user_id, session_id)
);
CREATE TABLE IF NOT EXISTS knowledge_pages (
    team_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    path TEXT NOT NULL,
    title TEXT NOT NULL,
    content TEXT NOT NULL,
    revision INTEGER NOT NULL,
    updated_at TEXT NOT NULL,
    PRIMARY KEY (team_id, agent_id, user_id, path)
);
CREATE TABLE IF NOT EXISTS knowledge_links (
    team_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    source_path TEXT NOT NULL,
    target_path TEXT NOT NULL,
    PRIMARY KEY (team_id, agent_id, user_id, source_path, target_path)
);
CREATE INDEX IF NOT EXISTS idx_knowledge_links_target
    ON knowledge_links (team_id, agent_id, user_id, target_path);
CREATE TABLE IF NOT EXISTS knowledge_chunks (
    team_id TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    path TEXT NOT NULL,
    chunk_index INTEGER NOT NULL,
    title TEXT NOT NULL,
    revision INTEGER NOT NULL,
    content TEXT NOT NULL,
    vector TEXT,
    PRIMARY KEY (team_id, agent_id, user_id, path, chunk_index)
);
CREATE TABLE IF NOT EXISTS knowledge_state (
    state_key TEXT PRIMARY KEY,
    state_value INTEGER NOT NULL
);
"""

_SCOPE_COLUMNS = "team_id = ? AND agent_id = ? AND user_id = ? AND session_id = ?"
_WORKSPACE_SCOPE_COLUMNS = "team_id = ? AND agent_id = ? AND user_id = ?"


class StoreConflictError(RuntimeError):
    code = STORE_CONFLICT_CODE

    def __init__(self, table: str, key: str) -> None:
        super().__init__(f"version conflict on {table}: {key}")
        self.table = table
        self.key = key


class IsolationError(RuntimeError):
    code = ISOLATION_VIOLATION_CODE

    def __init__(self, table: str) -> None:
        super().__init__(f"scoped read leaked rows of {table}")
        self.table = table


@dataclass(frozen=True, slots=True)
class PurgeReport:
    messages: int
    atoms: int
    scenes: int
    personas: int
    documents: int
    shards_removed: int


@dataclass(frozen=True, slots=True)
class IsolationSnapshot:
    messages: int
    atoms: int
    scenes: int
    personas: int
    documents: int


class MemoryStore:
    def __init__(self, directory: str | Path) -> None:
        self._directory = Path(directory)
        (self._directory / SHARD_DIRECTORY).mkdir(parents=True, exist_ok=True)
        self._lock = threading.RLock()
        self._connection = sqlite3.connect(self._directory / DATABASE_NAME, check_same_thread=False)
        self._connection.row_factory = sqlite3.Row
        self._connection.executescript(_SCHEMA)
        self._connection.execute(
            "INSERT OR IGNORE INTO knowledge_state (state_key, state_value) VALUES (?, 0)",
            (_KNOWLEDGE_REVISION_KEY,),
        )
        self._connection.commit()
        self._knowledge_corpus = KnowledgeCorpusCache()
        self._recall_corpus = RecallCorpusCache()
        self._hydrate_shards()

    @property
    def directory(self) -> Path:
        return self._directory

    def close(self) -> None:
        with self._lock:
            self._connection.close()

    def append(
        self,
        session_id: str,
        message: str,
        priority: int = 50,
        *,
        at: datetime | None = None,
        role: str = "user",
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> MemoryEntry:
        stamp = _aware(at)
        scope = (team_id, agent_id, user_id)
        with self._lock, self._connection:
            sequence = self._next_sequence(session_id, scope)
            self._connection.execute(
                "INSERT INTO l0_entries"
                " (team_id, agent_id, user_id, session_id, seq, role, message, priority, at, consumed)"
                " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)",
                (*scope, session_id, sequence, role, message, priority, _iso(stamp)),
            )
            self._append_shard(scope, session_id, sequence, role, message, priority, stamp)
            self._bump_recall_revision(session_id, scope)
        self._recall_corpus.invalidate(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
        return MemoryEntry(
            message=message,
            at=stamp,
            priority=priority,
            message_id=f"m{sequence:05d}",
            role=role,
        )

    def recent(
        self,
        session_id: str,
        limit: int,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[MemoryEntry]:
        if limit <= 0:
            return []
        rows = self._fetch(
            "SELECT seq, role, message, priority, at FROM l0_entries"
            f" WHERE {_SCOPE_COLUMNS} ORDER BY seq DESC LIMIT ?",
            (team_id, agent_id, user_id, session_id, limit),
        )
        return [_entry(row) for row in reversed(rows)]

    def messages(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[MemoryEntry]:
        rows = self._fetch(
            "SELECT seq, role, message, priority, at FROM l0_entries"
            f" WHERE {_SCOPE_COLUMNS} ORDER BY seq",
            (team_id, agent_id, user_id, session_id),
        )
        return [_entry(row) for row in rows]

    def count(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        return self._count(
            "l0_entries",
            f"WHERE {_SCOPE_COLUMNS}",
            (team_id, agent_id, user_id, session_id),
        )

    def sessions(self, *, team_id: str = SCOPE_DEFAULT, agent_id: str = SCOPE_DEFAULT, user_id: str = SCOPE_DEFAULT) -> tuple[str, ...]:
        return self._sessions("l0_entries", (team_id, agent_id, user_id))

    def list_scopes(self) -> tuple[tuple[str, str, str], ...]:
        rows = self._fetch(
            "SELECT team_id, agent_id, user_id FROM ("
            " SELECT team_id, agent_id, user_id FROM l0_entries"
            " UNION SELECT team_id, agent_id, user_id FROM l1_atoms"
            " UNION SELECT team_id, agent_id, user_id FROM scenes"
            " UNION SELECT team_id, agent_id, user_id FROM personas"
            " UNION SELECT team_id, agent_id, user_id FROM profiles"
            ") ORDER BY team_id, agent_id, user_id",
            (),
        )
        return tuple((str(row["team_id"]), str(row["agent_id"]), str(row["user_id"])) for row in rows)

    def drop_older_than(
        self,
        session_id: str,
        cutoff: datetime,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        cutoff_iso = _iso(_aware(cutoff))
        scope = (team_id, agent_id, user_id)
        with self._lock, self._connection:
            cursor = self._connection.execute(
                f"DELETE FROM l0_entries WHERE {_SCOPE_COLUMNS} AND at < ?",
                (team_id, agent_id, user_id, session_id, cutoff_iso),
            )
            self._trim_shard(scope, session_id, cutoff_iso)
            if cursor.rowcount > 0:
                self._bump_recall_revision(session_id, scope)
        if cursor.rowcount > 0:
            self._recall_corpus.invalidate(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
        return cursor.rowcount

    def pending(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[MemoryEntry]:
        rows = self._fetch(
            "SELECT seq, role, message, priority, at FROM l0_entries"
            f" WHERE {_SCOPE_COLUMNS} AND consumed = 0 ORDER BY seq",
            (team_id, agent_id, user_id, session_id),
        )
        return [_entry(row) for row in rows]

    def mark_consumed(
        self,
        session_id: str,
        message_ids: list[str] | tuple[str, ...],
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        marked = 0
        with self._lock, self._connection:
            for message_id in message_ids:
                cursor = self._connection.execute(
                    f"UPDATE l0_entries SET consumed = 1 WHERE {_SCOPE_COLUMNS} AND seq = ?",
                    (team_id, agent_id, user_id, session_id, _sequence_of(message_id)),
                )
                marked += cursor.rowcount
        return marked

    def put(
        self,
        atom: MemoryAtom,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> None:
        with self._lock, self._connection:
            self._connection.execute(
                "INSERT INTO l1_atoms (team_id, agent_id, user_id, session_id, atom_id, kind, text,"
                " priority, version, scene_name, source_ids, timestamps, created_at, updated_at)"
                " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
                " ON CONFLICT (team_id, agent_id, user_id, session_id, atom_id) DO UPDATE SET"
                " kind = excluded.kind, text = excluded.text, priority = excluded.priority,"
                " version = excluded.version, scene_name = excluded.scene_name,"
                " source_ids = excluded.source_ids, timestamps = excluded.timestamps,"
                " created_at = excluded.created_at, updated_at = excluded.updated_at",
                (
                    team_id,
                    agent_id,
                    user_id,
                    atom.session_id,
                    atom.atom_id,
                    atom.kind,
                    atom.content,
                    atom.priority,
                    atom.version,
                    atom.scene_name,
                    _json(atom.source_message_ids),
                    _json(atom.timestamps),
                    _iso(atom.created_at),
                    _iso(atom.updated_at),
                ),
            )
            self._bump_recall_revision(atom.session_id, (team_id, agent_id, user_id))
        self._recall_corpus.invalidate(atom.session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)

    def get(
        self,
        session_id: str,
        atom_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> MemoryAtom | None:
        rows = self._fetch(
            f"SELECT * FROM l1_atoms WHERE {_SCOPE_COLUMNS} AND atom_id = ?",
            (team_id, agent_id, user_id, session_id, atom_id),
        )
        return _atom(rows[0]) if rows else None

    def listed(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[MemoryAtom]:
        rows = self._fetch(
            f"SELECT * FROM l1_atoms WHERE {_SCOPE_COLUMNS} ORDER BY atom_id",
            (team_id, agent_id, user_id, session_id),
        )
        return [_atom(row) for row in rows]

    def remove(
        self,
        session_id: str,
        atom_ids: list[str] | tuple[str, ...],
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        removed = 0
        scope = (team_id, agent_id, user_id)
        with self._lock, self._connection:
            for atom_id in atom_ids:
                cursor = self._connection.execute(
                    f"DELETE FROM l1_atoms WHERE {_SCOPE_COLUMNS} AND atom_id = ?",
                    (team_id, agent_id, user_id, session_id, atom_id),
                )
                removed += cursor.rowcount
            if removed > 0:
                self._bump_recall_revision(session_id, scope)
        if removed > 0:
            self._recall_corpus.invalidate(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
        return removed

    def atom_count(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        return self._count(
            "l1_atoms",
            f"WHERE {_SCOPE_COLUMNS}",
            (team_id, agent_id, user_id, session_id),
        )

    def atom_sessions(self, *, team_id: str = SCOPE_DEFAULT, agent_id: str = SCOPE_DEFAULT, user_id: str = SCOPE_DEFAULT) -> tuple[str, ...]:
        return self._sessions("l1_atoms", (team_id, agent_id, user_id))

    def drop_atoms_older_than(
        self,
        session_id: str,
        cutoff: datetime,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        scope = (team_id, agent_id, user_id)
        with self._lock, self._connection:
            cursor = self._connection.execute(
                f"DELETE FROM l1_atoms WHERE {_SCOPE_COLUMNS} AND updated_at < ?",
                (team_id, agent_id, user_id, session_id, _iso(_aware(cutoff))),
            )
            if cursor.rowcount > 0:
                self._bump_recall_revision(session_id, scope)
        if cursor.rowcount > 0:
            self._recall_corpus.invalidate(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
        return cursor.rowcount

    def recall_revision(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        rows = self._fetch(
            f"SELECT state_value FROM memory_state WHERE {_SCOPE_COLUMNS}",
            (team_id, agent_id, user_id, session_id),
        )
        return int(rows[0]["state_value"]) if rows else 0

    def recall_corpus(
        self,
        session_id: str,
        *,
        max_candidates: int,
        message_limit: int,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> RecallCorpus:
        return self._recall_corpus.corpus(
            self,
            session_id,
            max_candidates=max_candidates,
            message_limit=message_limit,
            team_id=team_id,
            agent_id=agent_id,
            user_id=user_id,
        )

    def scenes(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[SceneRecord]:
        rows = self._fetch(
            f"SELECT * FROM scenes WHERE {_SCOPE_COLUMNS} ORDER BY priority DESC, path ASC",
            (team_id, agent_id, user_id, session_id),
        )
        return [_scene(row) for row in rows]

    def put_scene(
        self,
        session_id: str,
        record: SceneRecord,
        expected_version: int,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        if expected_version < 0:
            raise ValueError(f"expected_version must not be negative: {expected_version}")
        stamp = _iso(record.updated_at)
        with self._lock, self._connection:
            cursor = self._connection.execute(
                "UPDATE scenes SET path = ?, summary = ?, atom_versions = ?, priority = ?,"
                " updated_at = ?, version = version + 1"
                f" WHERE {_SCOPE_COLUMNS} AND scene_name = ? AND version = ?",
                (
                    record.path,
                    record.summary,
                    _json(record.atom_versions),
                    record.priority,
                    stamp,
                    team_id,
                    agent_id,
                    user_id,
                    session_id,
                    record.scene_name,
                    expected_version,
                ),
            )
            if cursor.rowcount == 0:
                exists = expected_version != 0 or self._scene_exists(
                    session_id, record.scene_name, (team_id, agent_id, user_id)
                )
                if exists:
                    raise StoreConflictError("scenes", f"{session_id}/{record.scene_name}")
                self._connection.execute(
                    "INSERT INTO scenes (team_id, agent_id, user_id, session_id, scene_name, path,"
                    " summary, atom_versions, priority, version, updated_at)"
                    " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)",
                    (
                        team_id,
                        agent_id,
                        user_id,
                        session_id,
                        record.scene_name,
                        record.path,
                        record.summary,
                        _json(record.atom_versions),
                        record.priority,
                        stamp,
                    ),
                )
        return expected_version + 1

    def replace_scenes(
        self,
        session_id: str,
        records: list[SceneRecord],
        *,
        now: datetime | None = None,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> None:
        stamp = _aware(now)
        scope = (team_id, agent_id, user_id)
        with self._lock, self._connection:
            rows = self._fetch(
                "SELECT scene_name, path, summary, atom_versions, priority, version FROM scenes"
                f" WHERE {_SCOPE_COLUMNS}",
                (*scope, session_id),
            )
            existing = {str(row["scene_name"]): row for row in rows}
            kept = set()
            for record in records:
                kept.add(record.scene_name)
                current = existing.get(record.scene_name)
                # A refresh whose derived content is unchanged must not bump the row version or updated_at.
                if current is not None and (
                    str(current["path"]) == record.path
                    and str(current["summary"]) == record.summary
                    and str(current["atom_versions"]) == _json(record.atom_versions)
                    and int(current["priority"]) == record.priority
                ):
                    continue
                self.put_scene(
                    session_id,
                    record,
                    0 if current is None else int(current["version"]),
                    team_id=team_id,
                    agent_id=agent_id,
                    user_id=user_id,
                )
            for orphan in set(existing) - kept:
                self._connection.execute(
                    f"DELETE FROM scenes WHERE {_SCOPE_COLUMNS} AND scene_name = ?",
                    (*scope, session_id, orphan),
                )
            self._write_state(session_id, _SCENE_REBUILT_STATE_KEY, _iso(stamp), scope)

    def rebuilt_at(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> datetime | None:
        value = self.read_state(session_id, _SCENE_REBUILT_STATE_KEY, team_id=team_id, agent_id=agent_id, user_id=user_id)
        return None if value is None else datetime.fromisoformat(value)

    def persona(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> PersonaRecord | None:
        rows = self._fetch(
            f"SELECT * FROM personas WHERE {_SCOPE_COLUMNS}",
            (team_id, agent_id, user_id, session_id),
        )
        return _persona(rows[0]) if rows else None

    def put_persona(
        self,
        record: PersonaRecord,
        expected_version: int,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        if expected_version < 0:
            raise ValueError(f"expected_version must not be negative: {expected_version}")
        scope = (team_id, agent_id, user_id)
        with self._lock, self._connection:
            cursor = self._connection.execute(
                "UPDATE personas SET content = ?, version = ?, source_versions = ?, updated_at = ?"
                f" WHERE {_SCOPE_COLUMNS} AND version = ?",
                (
                    record.content,
                    record.version,
                    _json(record.source_atom_versions),
                    _iso(record.updated_at),
                    team_id,
                    agent_id,
                    user_id,
                    record.session_id,
                    expected_version,
                ),
            )
            if cursor.rowcount == 0:
                if expected_version != 0 or self._persona_exists(record.session_id, scope):
                    raise StoreConflictError("personas", record.session_id)
                self._connection.execute(
                    "INSERT INTO personas (team_id, agent_id, user_id, session_id, content, version,"
                    " source_versions, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    (
                        team_id,
                        agent_id,
                        user_id,
                        record.session_id,
                        record.content,
                        record.version,
                        _json(record.source_atom_versions),
                        _iso(record.updated_at),
                    ),
                )
        return record.version

    def drop_persona(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> bool:
        with self._lock, self._connection:
            cursor = self._connection.execute(
                f"DELETE FROM personas WHERE {_SCOPE_COLUMNS}",
                (team_id, agent_id, user_id, session_id),
            )
        return cursor.rowcount > 0

    def read_doc(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> tuple[str, int]:
        rows = self._fetch(
            f"SELECT content, revision FROM profiles WHERE {_SCOPE_COLUMNS}",
            (team_id, agent_id, user_id, session_id),
        )
        if not rows:
            return "", 0
        return cast(str, rows[0]["content"]), cast(int, rows[0]["revision"])

    def compare_and_set_doc(
        self,
        session_id: str,
        content: str,
        expected_revision: int,
        *,
        now: datetime | None = None,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        if expected_revision < 0:
            raise ValueError(f"expected_revision must not be negative: {expected_revision}")
        stamp = _iso(_aware(now))
        with self._lock, self._connection:
            cursor = self._connection.execute(
                "UPDATE profiles SET content = ?, revision = ?, updated_at = ?"
                f" WHERE {_SCOPE_COLUMNS} AND revision = ?",
                (
                    content,
                    expected_revision + 1,
                    stamp,
                    team_id,
                    agent_id,
                    user_id,
                    session_id,
                    expected_revision,
                ),
            )
            if cursor.rowcount == 0:
                exists = self._count(
                    "profiles",
                    f"WHERE {_SCOPE_COLUMNS}",
                    (team_id, agent_id, user_id, session_id),
                )
                if exists > 0 or expected_revision != 0:
                    raise StoreConflictError("profiles", session_id)
                self._connection.execute(
                    "INSERT INTO profiles (team_id, agent_id, user_id, session_id, content, revision,"
                    " updated_at) VALUES (?, ?, ?, ?, ?, 1, ?)",
                    (team_id, agent_id, user_id, session_id, content, stamp),
                )
        return expected_revision + 1

    def knowledge_page(
        self,
        path: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> KnowledgePage | None:
        rows = self._fetch(
            "SELECT path, title, content, revision, updated_at FROM knowledge_pages"
            f" WHERE {_WORKSPACE_SCOPE_COLUMNS} AND path = ?",
            (team_id, agent_id, user_id, path),
        )
        return _knowledge_page(rows[0]) if rows else None

    def knowledge_pages(
        self,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[KnowledgePage]:
        rows = self._fetch(
            "SELECT path, title, content, revision, updated_at FROM knowledge_pages"
            f" WHERE {_WORKSPACE_SCOPE_COLUMNS} ORDER BY path",
            (team_id, agent_id, user_id),
        )
        return [_knowledge_page(row) for row in rows]

    def knowledge_corpus(
        self,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> KnowledgeCorpus:
        return self._knowledge_corpus.corpus(self, team_id=team_id, agent_id=agent_id, user_id=user_id)

    def knowledge_revision(self) -> int:
        rows = self._fetch(
            "SELECT state_value FROM knowledge_state WHERE state_key = ?",
            (_KNOWLEDGE_REVISION_KEY,),
        )
        return int(rows[0]["state_value"])

    def knowledge_chunks(
        self,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[KnowledgeChunk]:
        rows = self._fetch(
            "SELECT path, chunk_index, title, revision, content, vector FROM knowledge_chunks"
            f" WHERE {_WORKSPACE_SCOPE_COLUMNS} ORDER BY path, chunk_index",
            (team_id, agent_id, user_id),
        )
        return [_knowledge_chunk(row) for row in rows]

    def knowledge_chunk_stats(
        self,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> dict[str, tuple[int, int]]:
        rows = self._fetch(
            "SELECT path, COUNT(*) AS chunk_count,"
            " SUM(CASE WHEN vector IS NULL THEN 0 ELSE 1 END) AS embedded_count"
            f" FROM knowledge_chunks WHERE {_WORKSPACE_SCOPE_COLUMNS} GROUP BY path",
            (team_id, agent_id, user_id),
        )
        return {
            str(row["path"]): (int(row["chunk_count"]), int(row["embedded_count"]))
            for row in rows
        }

    def knowledge_chunk_corpus(
        self,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> ChunkCorpus:
        return self._knowledge_corpus.chunk_corpus(
            self, team_id=team_id, agent_id=agent_id, user_id=user_id
        )

    def save_knowledge_chunks(
        self,
        path: str,
        title: str,
        revision: int,
        chunks: Sequence[tuple[str, tuple[float, ...] | None]],
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> int:
        scope = (team_id, agent_id, user_id)
        with self._lock, self._connection:
            self._connection.execute(
                f"DELETE FROM knowledge_chunks WHERE {_WORKSPACE_SCOPE_COLUMNS} AND path = ?",
                (*scope, path),
            )
            self._connection.executemany(
                "INSERT INTO knowledge_chunks (team_id, agent_id, user_id, path, chunk_index,"
                " title, revision, content, vector) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                [
                    (*scope, path, index, title, revision, content, _vector_json(vector))
                    for index, (content, vector) in enumerate(chunks, start=1)
                ],
            )
            self._bump_knowledge_revision()
        self._knowledge_corpus.invalidate(team_id=team_id, agent_id=agent_id, user_id=user_id)
        return len(chunks)

    def save_knowledge_page(
        self,
        path: str,
        title: str,
        content: str,
        links: tuple[str, ...],
        *,
        now: datetime | None = None,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> KnowledgePage:
        scope = (team_id, agent_id, user_id)
        stamp = _aware(now)
        with self._lock, self._connection:
            existing = self.knowledge_page(path, team_id=team_id, agent_id=agent_id, user_id=user_id)
            if (
                existing is not None
                and existing.title == title
                and existing.content == content
                and self.knowledge_links_from(path, team_id=team_id, agent_id=agent_id, user_id=user_id)
                == list(links)
            ):
                return existing
            revision = 1 if existing is None else existing.revision + 1
            self._connection.execute(
                "INSERT INTO knowledge_pages (team_id, agent_id, user_id, path, title, content,"
                " revision, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
                " ON CONFLICT (team_id, agent_id, user_id, path) DO UPDATE SET"
                " title = excluded.title, content = excluded.content,"
                " revision = excluded.revision, updated_at = excluded.updated_at",
                (*scope, path, title, content, revision, _iso(stamp)),
            )
            self._connection.execute(
                f"DELETE FROM knowledge_links WHERE {_WORKSPACE_SCOPE_COLUMNS} AND source_path = ?",
                (*scope, path),
            )
            for target in links:
                self._connection.execute(
                    "INSERT INTO knowledge_links (team_id, agent_id, user_id, source_path, target_path)"
                    " VALUES (?, ?, ?, ?, ?)",
                    (*scope, path, target),
                )
            self._bump_knowledge_revision()
        self._knowledge_corpus.invalidate(team_id=team_id, agent_id=agent_id, user_id=user_id)
        return KnowledgePage(path=path, title=title, content=content, revision=revision, updated_at=stamp)

    def delete_knowledge_page(
        self,
        path: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> bool:
        scope = (team_id, agent_id, user_id)
        with self._lock, self._connection:
            cursor = self._connection.execute(
                f"DELETE FROM knowledge_pages WHERE {_WORKSPACE_SCOPE_COLUMNS} AND path = ?",
                (*scope, path),
            )
            if cursor.rowcount == 0:
                return False
            self._connection.execute(
                f"DELETE FROM knowledge_links WHERE {_WORKSPACE_SCOPE_COLUMNS} AND source_path = ?",
                (*scope, path),
            )
            self._connection.execute(
                f"DELETE FROM knowledge_chunks WHERE {_WORKSPACE_SCOPE_COLUMNS} AND path = ?",
                (*scope, path),
            )
            self._bump_knowledge_revision()
        self._knowledge_corpus.invalidate(team_id=team_id, agent_id=agent_id, user_id=user_id)
        return True

    def knowledge_links_from(
        self,
        path: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[str]:
        rows = self._fetch(
            "SELECT target_path FROM knowledge_links"
            f" WHERE {_WORKSPACE_SCOPE_COLUMNS} AND source_path = ? ORDER BY target_path",
            (team_id, agent_id, user_id, path),
        )
        return [str(row["target_path"]) for row in rows]

    def knowledge_links_to(
        self,
        path: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> list[str]:
        rows = self._fetch(
            "SELECT source_path FROM knowledge_links"
            f" WHERE {_WORKSPACE_SCOPE_COLUMNS} AND target_path = ? ORDER BY source_path",
            (team_id, agent_id, user_id, path),
        )
        return [str(row["source_path"]) for row in rows]

    def read_state(
        self,
        session_id: str,
        key: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> str | None:
        rows = self._fetch(
            f"SELECT state_value FROM store_state WHERE {_SCOPE_COLUMNS} AND state_key = ?",
            (team_id, agent_id, user_id, session_id, key),
        )
        return cast(str, rows[0]["state_value"]) if rows else None

    def write_state(
        self,
        session_id: str,
        key: str,
        value: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> None:
        with self._lock, self._connection:
            self._write_state(session_id, key, value, (team_id, agent_id, user_id))

    def scoped_counts(
        self,
        session_id: str,
        *,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> dict[str, int]:
        scope = (team_id, agent_id, user_id, session_id)
        return {
            "l0_entries": self._count("l0_entries", f"WHERE {_SCOPE_COLUMNS}", scope),
            "l1_atoms": self._count("l1_atoms", f"WHERE {_SCOPE_COLUMNS}", scope),
            "scenes": self._count("scenes", f"WHERE {_SCOPE_COLUMNS}", scope),
            "personas": self._count("personas", f"WHERE {_SCOPE_COLUMNS}", scope),
            "profiles": self._count("profiles", f"WHERE {_SCOPE_COLUMNS}", scope),
        }

    def purge_session(
        self,
        session_id: str,
        *,
        keep_assets: bool = False,
        team_id: str = SCOPE_DEFAULT,
        agent_id: str = SCOPE_DEFAULT,
        user_id: str = SCOPE_DEFAULT,
    ) -> PurgeReport:
        scope = (team_id, agent_id, user_id)
        counts = self.scoped_counts(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
        with self._lock, self._connection:
            for table in ("l0_entries", "l1_atoms", "scenes", "personas", "profiles"):
                self._connection.execute(
                    f"DELETE FROM {table} WHERE {_SCOPE_COLUMNS}",
                    (*scope, session_id),
                )
            self._connection.execute(
                f"DELETE FROM store_state WHERE {_SCOPE_COLUMNS}",
                (*scope, session_id),
            )
            # The recall revision row outlives the purge so a stale cached corpus can never match again.
            self._bump_recall_revision(session_id, scope)
        self._recall_corpus.invalidate(session_id, team_id=team_id, agent_id=agent_id, user_id=user_id)
        shards_removed = 0
        if not keep_assets:
            shard = self._shard_path(scope, session_id)
            if shard.exists():
                shard.unlink()
                shards_removed = 1
        return PurgeReport(
            messages=counts["l0_entries"],
            atoms=counts["l1_atoms"],
            scenes=counts["scenes"],
            personas=counts["personas"],
            documents=counts["profiles"],
            shards_removed=shards_removed,
        )

    def _bump_recall_revision(self, session_id: str, scope: tuple[str, str, str]) -> None:
        self._connection.execute(
            "INSERT INTO memory_state (team_id, agent_id, user_id, session_id, state_value)"
            " VALUES (?, ?, ?, ?, 1)"
            " ON CONFLICT (team_id, agent_id, user_id, session_id)"
            " DO UPDATE SET state_value = state_value + 1",
            (*scope, session_id),
        )

    def _bump_knowledge_revision(self) -> None:
        self._connection.execute(
            "INSERT INTO knowledge_state (state_key, state_value) VALUES (?, 1)"
            " ON CONFLICT (state_key) DO UPDATE SET state_value = state_value + 1",
            (_KNOWLEDGE_REVISION_KEY,),
        )

    def _write_state(self, session_id: str, key: str, value: str, scope: tuple[str, str, str]) -> None:
        self._connection.execute(
            "INSERT INTO store_state (team_id, agent_id, user_id, session_id, state_key, state_value)"
            " VALUES (?, ?, ?, ?, ?, ?)"
            " ON CONFLICT (team_id, agent_id, user_id, session_id, state_key)"
            " DO UPDATE SET state_value = excluded.state_value",
            (*scope, session_id, key, value),
        )

    def _scene_exists(self, session_id: str, scene_name: str, scope: tuple[str, str, str]) -> bool:
        return bool(self._fetch(
            f"SELECT 1 FROM scenes WHERE {_SCOPE_COLUMNS} AND scene_name = ?",
            (*scope, session_id, scene_name),
        ))

    def _persona_exists(self, session_id: str, scope: tuple[str, str, str]) -> bool:
        return bool(self._fetch(
            f"SELECT 1 FROM personas WHERE {_SCOPE_COLUMNS}",
            (*scope, session_id),
        ))

    def _fetch(self, sql: str, parameters: tuple[object, ...]) -> list[sqlite3.Row]:
        with self._lock:
            return self._connection.execute(sql, parameters).fetchall()

    def _count(self, table: str, where: str, parameters: tuple[object, ...]) -> int:
        rows = self._fetch(f"SELECT COUNT(*) AS total FROM {table} {where}", parameters)
        return int(rows[0]["total"])

    def _sessions(self, table: str, scope: tuple[str, str, str]) -> tuple[str, ...]:
        rows = self._fetch(
            f"SELECT DISTINCT session_id FROM {table}"
            " WHERE team_id = ? AND agent_id = ? AND user_id = ? ORDER BY session_id",
            scope,
        )
        return tuple(str(row["session_id"]) for row in rows)

    def _next_sequence(self, session_id: str, scope: tuple[str, str, str]) -> int:
        rows = self._fetch(
            f"SELECT COALESCE(MAX(seq), 0) AS last FROM l0_entries WHERE {_SCOPE_COLUMNS}",
            (*scope, session_id),
        )
        return int(rows[0]["last"]) + 1

    def _shard_path(self, scope: tuple[str, str, str], session_id: str) -> Path:
        key = (*scope, session_id)
        digest = hashlib.sha256("\x1f".join(key).encode("utf-8")).hexdigest()[:16]
        safe = re.sub(r"[^A-Za-z0-9_.-]+", "_", session_id).strip("_.-")[:48] or "session"
        return self._directory / SHARD_DIRECTORY / f"{safe}-{digest}.jsonl"

    def _append_shard(
        self,
        scope: tuple[str, str, str],
        session_id: str,
        sequence: int,
        role: str,
        message: str,
        priority: int,
        stamp: datetime,
    ) -> None:
        row = {
            "team_id": scope[0],
            "agent_id": scope[1],
            "user_id": scope[2],
            "session_id": session_id,
            "seq": sequence,
            "role": role,
            "message": message,
            "priority": priority,
            "at": _iso(stamp),
        }
        with open(self._shard_path(scope, session_id), "a", encoding="utf-8") as shard:
            shard.write(json.dumps(row, ensure_ascii=False, sort_keys=True) + "\n")

    def _trim_shard(self, scope: tuple[str, str, str], session_id: str, cutoff_iso: str) -> None:
        shard = self._shard_path(scope, session_id)
        if not shard.exists():
            return
        lines = shard.read_text(encoding="utf-8").splitlines()
        kept: list[str] = []
        for index, line in enumerate(lines):
            if not line.strip():
                continue
            try:
                row = json.loads(line)
            except json.JSONDecodeError as error:
                # A torn tail line is what a crash mid-append leaves behind; corruption elsewhere stays fatal.
                if index == len(lines) - 1:
                    break
                raise ValueError(f"corrupt L0 shard {shard} line {index + 1}") from error
            if isinstance(row, dict) and str(row.get("at", "")) >= cutoff_iso:
                kept.append(line)
        if not kept:
            shard.unlink()
            return
        handle, temporary = tempfile.mkstemp(dir=shard.parent, prefix=f".{shard.stem}-", suffix=".tmp")
        try:
            with os.fdopen(handle, "w", encoding="utf-8") as stream:
                stream.writelines(f"{line}\n" for line in kept)
            os.replace(temporary, shard)
        finally:
            if os.path.exists(temporary):
                os.unlink(temporary)

    def _hydrate_shards(self) -> None:
        hydrated: set[tuple[str, str, str, str]] = set()
        for path in sorted((self._directory / SHARD_DIRECTORY).glob("*.jsonl")):
            lines = path.read_text(encoding="utf-8").splitlines()
            for index, line in enumerate(lines):
                if not line.strip():
                    continue
                try:
                    row = json.loads(line)
                except json.JSONDecodeError as error:
                    # A torn tail line is what a crash mid-append leaves behind; earlier lines are intact.
                    if index == len(lines) - 1:
                        break
                    raise ValueError(f"corrupt L0 shard {path} line {index + 1}") from error
                if not isinstance(row, dict) or "session_id" not in row or "seq" not in row:
                    raise ValueError(f"invalid L0 shard row in {path} line {index + 1}")
                scope = (
                    row.get("team_id", SCOPE_DEFAULT),
                    row.get("agent_id", SCOPE_DEFAULT),
                    row.get("user_id", SCOPE_DEFAULT),
                )
                cursor = self._connection.execute(
                    "INSERT OR IGNORE INTO l0_entries"
                    " (team_id, agent_id, user_id, session_id, seq, role, message, priority, at, consumed)"
                    " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    (
                        *scope,
                        row["session_id"],
                        row["seq"],
                        row.get("role", "user"),
                        row["message"],
                        row["priority"],
                        row["at"],
                        1 if row.get("consumed") else 0,
                    ),
                )
                if cursor.rowcount > 0:
                    hydrated.add((*scope, row["session_id"]))
        for team_id, agent_id, user_id, session_id in hydrated:
            self._bump_recall_revision(session_id, (team_id, agent_id, user_id))
        self._connection.commit()


def open_store(directory: str | Path) -> MemoryStore:
    return MemoryStore(directory)


def assert_isolation(
    store: MemoryStore,
    session_id: str,
    *,
    team_id: str = SCOPE_DEFAULT,
    agent_id: str = SCOPE_DEFAULT,
    user_id: str = SCOPE_DEFAULT,
) -> IsolationSnapshot:
    scope = {"team_id": team_id, "agent_id": agent_id, "user_id": user_id}
    content, revision = store.read_doc(session_id, **scope)
    snapshot = IsolationSnapshot(
        messages=store.count(session_id, **scope),
        atoms=store.atom_count(session_id, **scope),
        scenes=len(store.scenes(session_id, **scope)),
        personas=0 if store.persona(session_id, **scope) is None else 1,
        documents=0 if (content, revision) == ("", 0) else 1,
    )
    expected = store.scoped_counts(session_id, **scope)
    checks = (
        ("l0_entries", snapshot.messages),
        ("l1_atoms", snapshot.atoms),
        ("scenes", snapshot.scenes),
        ("personas", snapshot.personas),
        ("profiles", snapshot.documents),
    )
    for table, observed in checks:
        if expected.get(table) != observed:
            raise IsolationError(table)
    return snapshot


def _aware(stamp: datetime | None) -> datetime:
    value = datetime.now(UTC) if stamp is None else stamp
    if value.tzinfo is None:
        raise ValueError(f"store requires a timezone-aware timestamp: {stamp!r}")
    return value


def _iso(stamp: datetime) -> str:
    return _aware(stamp).astimezone(UTC).isoformat()


def _json(values: tuple[object, ...]) -> str:
    return json.dumps(list(values), ensure_ascii=False)


def _sequence_of(message_id: str) -> int:
    if not message_id.startswith("m") or not message_id[1:].isdigit():
        raise ValueError(f"not an L0 message id: {message_id!r}")
    return int(message_id[1:])


def _entry(row: sqlite3.Row) -> MemoryEntry:
    return MemoryEntry(
        message=cast(str, row["message"]),
        at=datetime.fromisoformat(row["at"]),
        priority=cast(int, row["priority"]),
        message_id=f"m{int(row['seq']):05d}",
        role=cast(str, row["role"]),
    )


def _atom(row: sqlite3.Row) -> MemoryAtom:
    return MemoryAtom(
        atom_id=cast(str, row["atom_id"]),
        session_id=cast(str, row["session_id"]),
        kind=cast(AtomKind, row["kind"]),
        content=cast(str, row["text"]),
        priority=cast(int, row["priority"]),
        scene_name=cast(str, row["scene_name"]),
        source_message_ids=tuple(json.loads(row["source_ids"])),
        timestamps=tuple(json.loads(row["timestamps"])),
        version=cast(int, row["version"]),
        created_at=datetime.fromisoformat(row["created_at"]),
        updated_at=datetime.fromisoformat(row["updated_at"]),
    )


def _scene(row: sqlite3.Row) -> SceneRecord:
    return SceneRecord(
        path=cast(str, row["path"]),
        scene_name=cast(str, row["scene_name"]),
        summary=cast(str, row["summary"]),
        atom_versions=tuple((str(atom_id), int(version)) for atom_id, version in json.loads(row["atom_versions"])),
        updated_at=datetime.fromisoformat(row["updated_at"]),
        priority=cast(int, row["priority"]),
    )


def _persona(row: sqlite3.Row) -> PersonaRecord:
    return PersonaRecord(
        session_id=cast(str, row["session_id"]),
        content=cast(str, row["content"]),
        version=cast(int, row["version"]),
        source_atom_versions=tuple(
            (str(atom_id), int(version)) for atom_id, version in json.loads(row["source_versions"])
        ),
        updated_at=datetime.fromisoformat(row["updated_at"]),
    )


def _knowledge_page(row: sqlite3.Row) -> KnowledgePage:
    return KnowledgePage(
        path=cast(str, row["path"]),
        title=cast(str, row["title"]),
        content=cast(str, row["content"]),
        revision=cast(int, row["revision"]),
        updated_at=datetime.fromisoformat(row["updated_at"]),
    )


def _knowledge_chunk(row: sqlite3.Row) -> KnowledgeChunk:
    raw = row["vector"]
    return KnowledgeChunk(
        path=cast(str, row["path"]),
        index=int(row["chunk_index"]),
        title=cast(str, row["title"]),
        revision=cast(int, row["revision"]),
        content=cast(str, row["content"]),
        vector=None if raw is None else tuple(float(value) for value in json.loads(raw)),
    )


def _vector_json(vector: tuple[float, ...] | None) -> str | None:
    return None if vector is None else json.dumps(list(vector))
