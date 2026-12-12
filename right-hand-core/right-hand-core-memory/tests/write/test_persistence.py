"""Behavior checks for the durable SQLite store, JSONL shards, isolation, and CAS versions."""

import json
import tempfile
import unittest
from datetime import UTC, datetime, timedelta
from pathlib import Path

from write.atoms import MemoryAtom
from write.persona import PersonaRecord
from write.persistence import (
    IsolationError,
    IsolationSnapshot,
    MemoryStore,
    StoreConflictError,
    assert_isolation,
    open_store,
)
from write.scenes import SceneRecord

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


def atom(atom_id, session="sess", *, content="gradient brushes for posters", version=1, at=STAMP):
    return MemoryAtom(
        atom_id=atom_id,
        session_id=session,
        kind="episodic",
        content=content,
        priority=70,
        scene_name="studio",
        source_message_ids=(f"src-{atom_id}",),
        timestamps=(at.isoformat(),),
        version=version,
        created_at=at,
        updated_at=at,
    )


def scene(scene_name="studio", *, at=STAMP, summary="gradient brushes", atom_version=1):
    return SceneRecord(
        path=f"scenes/{scene_name}.md",
        scene_name=scene_name,
        summary=summary,
        atom_versions=(("a-1", atom_version),),
        updated_at=at,
        priority=70,
    )


class StoreTestCase(unittest.TestCase):
    def setUp(self):
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)

    def open(self) -> MemoryStore:
        store = open_store(self.directory)
        self.addCleanup(store.close)
        return store


class MessageLogTest(StoreTestCase):
    def test_appended_messages_survive_reopen_with_roles(self):
        store = self.open()
        store.append("s1", "gradient brushes for posters", at=STAMP, role="user")
        store.append("s1", "muted palettes for editors", at=STAMP + timedelta(seconds=1), role="assistant")
        store.close()

        reopened = self.open()
        entries = reopened.messages("s1")

        self.assertEqual([entry.message for entry in entries], ["gradient brushes for posters", "muted palettes for editors"])
        self.assertEqual([entry.role for entry in entries], ["user", "assistant"])
        self.assertEqual([entry.message_id for entry in entries], ["m00001", "m00002"])
        self.assertEqual(reopened.recent("s1", 1)[0].message, "muted palettes for editors")
        self.assertEqual(reopened.sessions(), ("s1",))

    def test_shard_lines_rehydrate_when_the_database_is_lost(self):
        store = self.open()
        store.append("s1", "gradient brushes for posters", at=STAMP)
        store.append("s1", "muted palettes for editors", at=STAMP)
        store.close()
        for database_file in self.directory.glob("memory.db*"):
            database_file.unlink()

        reopened = self.open()

        self.assertEqual(reopened.count("s1"), 2)
        continued = reopened.append("s1", "third note", at=STAMP)
        self.assertEqual(continued.message_id, "m00003")

    def test_torn_shard_tail_is_tolerated_on_reopen(self):
        store = self.open()
        store.append("s1", "gradient brushes for posters", at=STAMP)
        shard = next((self.directory / "l0").glob("*.jsonl"))
        with open(shard, "a", encoding="utf-8") as stream:
            stream.write('{"session_id": "s1", "seq": 2, "mess')
        store.close()
        for database_file in self.directory.glob("memory.db*"):
            database_file.unlink()

        reopened = self.open()

        self.assertEqual(reopened.count("s1"), 1)

    def test_pending_and_mark_consumed_track_consolidation(self):
        store = self.open()
        first = store.append("s1", "gradient brushes for posters", at=STAMP)
        store.append("s1", "muted palettes for editors", at=STAMP)

        pending = store.pending("s1")
        marked = store.mark_consumed("s1", (first.message_id,))

        self.assertEqual(len(pending), 2)
        self.assertEqual(marked, 1)
        self.assertEqual([entry.message for entry in store.pending("s1")], ["muted palettes for editors"])

    def test_drop_older_than_trims_rows_and_shard_lines(self):
        store = self.open()
        store.append("s1", "old note about gradients", at=STAMP - timedelta(days=5))
        store.append("s1", "fresh note about gradients", at=STAMP)

        removed = store.drop_older_than("s1", STAMP - timedelta(days=1))

        self.assertEqual(removed, 1)
        self.assertEqual([entry.message for entry in store.messages("s1")], ["fresh note about gradients"])
        shard = next((self.directory / "l0").glob("*.jsonl"))
        self.assertEqual(len([line for line in shard.read_text().splitlines() if line.strip()]), 1)

    def test_drop_older_than_removes_the_shard_when_every_line_expires(self):
        store = self.open()
        store.append("s1", "old note about gradients", at=STAMP - timedelta(days=5))

        removed = store.drop_older_than("s1", STAMP)

        self.assertEqual(removed, 1)
        self.assertEqual(list((self.directory / "l0").glob("*.jsonl")), [])
        store.close()
        reopened = self.open()
        self.assertEqual(reopened.count("s1"), 0)

    def test_drop_older_than_reports_a_corrupt_middle_shard_line(self):
        store = self.open()
        store.append("s1", "old note about gradients", at=STAMP - timedelta(days=5))
        store.append("s1", "fresh note about gradients", at=STAMP)
        shard = next((self.directory / "l0").glob("*.jsonl"))
        lines = shard.read_text().splitlines()
        shard.write_text("\n".join([lines[0], "{not json", lines[1]]) + "\n")

        with self.assertRaises(ValueError):
            store.drop_older_than("s1", STAMP - timedelta(days=1))

        self.assertEqual(store.count("s1"), 2)


class AtomRoundTripTest(StoreTestCase):
    def test_atoms_round_trip_across_reopen(self):
        store = self.open()
        record = atom("a-1")
        store.put(record)
        store.close()

        reopened = self.open()

        self.assertEqual(reopened.get("sess", "a-1"), record)
        self.assertEqual(reopened.atom_count("sess"), 1)
        self.assertEqual(reopened.atom_sessions(), ("sess",))
        self.assertEqual(reopened.remove("sess", ["a-1"]), 1)
        self.assertEqual(reopened.listed("sess"), [])

    def test_drop_atoms_older_than_only_removes_expired_rows(self):
        store = self.open()
        store.put(atom("a-old", at=STAMP - timedelta(days=5)))
        store.put(atom("a-new", at=STAMP))

        removed = store.drop_atoms_older_than("sess", STAMP - timedelta(days=1))

        self.assertEqual(removed, 1)
        self.assertEqual([record.atom_id for record in store.listed("sess")], ["a-new"])


class OptimisticVersionTest(StoreTestCase):
    def test_scene_update_with_a_stale_version_conflicts(self):
        store = self.open()
        store.replace_scenes("s1", [scene()], now=STAMP)

        with self.assertRaises(StoreConflictError) as raised:
            store.put_scene("s1", scene(), expected_version=0)

        self.assertEqual(raised.exception.code, "20002")
        self.assertEqual(raised.exception.table, "scenes")

    def test_identical_scene_replacements_keep_the_content_stamp(self):
        store = self.open()
        store.replace_scenes("s1", [scene()], now=STAMP)
        store.replace_scenes("s1", [scene(at=STAMP + timedelta(seconds=1))], now=STAMP + timedelta(seconds=1))

        self.assertEqual([record.updated_at for record in store.scenes("s1")], [STAMP])
        self.assertEqual(store.rebuilt_at("s1"), STAMP + timedelta(seconds=1))

    def test_changed_scene_content_advances_the_row_stamp(self):
        store = self.open()
        store.replace_scenes("s1", [scene()], now=STAMP)
        changed_at = STAMP + timedelta(seconds=1)
        store.replace_scenes(
            "s1",
            [scene(at=changed_at, summary="gradient brushes and palettes", atom_version=2)],
            now=changed_at,
        )

        updated = store.scenes("s1")[0]
        self.assertEqual(updated.summary, "gradient brushes and palettes")
        self.assertEqual(updated.atom_versions, (("a-1", 2),))
        self.assertEqual(updated.updated_at, changed_at)

    def test_persona_update_with_a_stale_version_conflicts(self):
        store = self.open()
        record = PersonaRecord(
            session_id="s1",
            content="# Persona\n\n- [persona] muted palettes",
            version=1,
            source_atom_versions=(("a-1", 1),),
            updated_at=STAMP,
        )
        store.put_persona(record, expected_version=0)

        with self.assertRaises(StoreConflictError) as raised:
            store.put_persona(record, expected_version=0)

        self.assertEqual(raised.exception.code, "20002")
        self.assertEqual(store.persona("s1"), record)

    def test_doc_compare_and_set_rejects_a_stale_revision(self):
        store = self.open()

        self.assertEqual(store.read_doc("s1"), ("", 0))
        self.assertEqual(store.compare_and_set_doc("s1", "first", 0), 1)
        self.assertEqual(store.read_doc("s1"), ("first", 1))
        with self.assertRaises(StoreConflictError) as raised:
            store.compare_and_set_doc("s1", "stale", 0)

        self.assertEqual(raised.exception.code, "20002")
        self.assertEqual(store.compare_and_set_doc("s1", "second", 1), 2)
        self.assertEqual(store.read_doc("s1"), ("second", 2))


class IsolationTest(StoreTestCase):
    def test_scope_dimensions_keep_a_shared_session_id_apart(self):
        store = self.open()
        store.append("shared", "team a note", at=STAMP, team_id="alpha")
        store.append("shared", "team b note", at=STAMP, team_id="beta")
        store.put(atom("a-1", "shared"), team_id="alpha")

        self.assertEqual([entry.message for entry in store.messages("shared", team_id="alpha")], ["team a note"])
        self.assertEqual([entry.message for entry in store.messages("shared", team_id="beta")], ["team b note"])
        self.assertEqual(store.count("shared", team_id="alpha"), 1)
        self.assertEqual(store.atom_count("shared", team_id="beta"), 0)
        self.assertEqual(store.read_doc("shared", team_id="alpha"), ("", 0))
        self.assertEqual(assert_isolation(store, "shared", team_id="alpha"), IsolationSnapshot(1, 1, 0, 0, 0))
        self.assertEqual(assert_isolation(store, "shared", team_id="beta"), IsolationSnapshot(1, 0, 0, 0, 0))

    def test_assert_isolation_flags_scoped_read_drift(self):
        class DriftedStore:
            def read_doc(self, session_id, **scope):
                return "", 0

            def count(self, session_id, **scope):
                return 2

            def atom_count(self, session_id, **scope):
                return 0

            def scenes(self, session_id, **scope):
                return []

            def persona(self, session_id, **scope):
                return None

            def scoped_counts(self, session_id, **scope):
                return {"l0_entries": 1, "l1_atoms": 0, "scenes": 0, "personas": 0, "profiles": 0}

        with self.assertRaises(IsolationError) as raised:
            assert_isolation(DriftedStore(), "shared")

        self.assertEqual(raised.exception.code, "20003")
        self.assertEqual(raised.exception.table, "l0_entries")


class ScopeListingTest(StoreTestCase):
    def test_list_scopes_returns_every_scope_holding_data(self):
        store = self.open()
        store.append("s1", "team a note", at=STAMP, team_id="alpha")
        store.put(atom("a-1", "s1"), team_id="beta", agent_id="writer")
        store.replace_scenes("s1", [scene()], now=STAMP, user_id="u-1")

        self.assertEqual(
            store.list_scopes(),
            (("*", "*", "u-1"), ("alpha", "*", "*"), ("beta", "writer", "*")),
        )

    def test_list_scopes_is_empty_for_a_fresh_store(self):
        self.assertEqual(self.open().list_scopes(), ())


class PurgeTest(StoreTestCase):
    def test_purge_removes_rows_and_shards(self):
        store = self.open()
        store.append("s1", "gradient brushes for posters", at=STAMP)
        store.put(atom("a-1", "s1"))
        store.replace_scenes("s1", [scene()], now=STAMP)
        store.compare_and_set_doc("s1", "doc", 0)

        report = store.purge_session("s1")

        self.assertEqual(report.messages, 1)
        self.assertEqual(report.atoms, 1)
        self.assertEqual(report.scenes, 1)
        self.assertEqual(report.documents, 1)
        self.assertEqual(report.shards_removed, 1)
        self.assertEqual(store.messages("s1"), [])
        self.assertEqual(store.atom_count("s1"), 0)
        self.assertEqual(store.scenes("s1"), [])
        self.assertEqual(store.read_doc("s1"), ("", 0))
        self.assertEqual(list((self.directory / "l0").glob("*.jsonl")), [])

    def test_purge_with_kept_assets_preserves_the_raw_shard(self):
        store = self.open()
        store.append("s1", "gradient brushes for posters", at=STAMP)

        report = store.purge_session("s1", keep_assets=True)

        self.assertEqual(report.shards_removed, 0)
        self.assertEqual(store.count("s1"), 0)
        self.assertEqual(len(list((self.directory / "l0").glob("*.jsonl"))), 1)


class ValidationTest(StoreTestCase):
    def test_naive_timestamps_are_rejected(self):
        store = self.open()

        with self.assertRaises(ValueError):
            store.append("s1", "gradient brushes", at=datetime(2026, 3, 1, 9, 0))

    def test_invalid_message_ids_are_rejected_by_mark_consumed(self):
        store = self.open()
        store.append("s1", "gradient brushes", at=STAMP)

        with self.assertRaises(ValueError):
            store.mark_consumed("s1", ("bogus",))

    def test_negative_versions_and_revisions_are_rejected(self):
        store = self.open()

        with self.assertRaises(ValueError):
            store.put_scene("s1", scene(), expected_version=-1)
        with self.assertRaises(ValueError):
            store.compare_and_set_doc("s1", "doc", -1)

    def test_corrupt_middle_shard_line_is_reported(self):
        store = self.open()
        store.append("s1", "gradient brushes", at=STAMP)
        shard = next((self.directory / "l0").glob("*.jsonl"))
        lines = shard.read_text().splitlines()
        shard.write_text("\n".join([lines[0], "{not json", json.dumps({"session_id": "s1", "seq": 3})]) + "\n")
        store.close()

        with self.assertRaises(ValueError):
            open_store(self.directory)


if __name__ == "__main__":
    unittest.main()
