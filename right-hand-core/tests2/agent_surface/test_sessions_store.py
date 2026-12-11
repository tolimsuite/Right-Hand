"""Behavior checks for the in-memory session store and its branchable history."""

import itertools
import unittest
from datetime import UTC, datetime, timedelta

from sessions.store import SessionStore

START = datetime(2026, 1, 5, 9, 0, tzinfo=UTC)


class SteppingClock:
    def __init__(self, start: datetime) -> None:
        self._current = start

    def __call__(self) -> datetime:
        current = self._current
        self._current += timedelta(minutes=1)
        return current


def build_store() -> SessionStore:
    ids = itertools.count(1)
    return SessionStore(clock=SteppingClock(START), id_factory=lambda: f"session-{next(ids)}")


class SessionLifecycleTest(unittest.TestCase):
    def test_create_returns_a_root_session_with_utc_timestamps(self):
        store = build_store()

        session = store.create("Harbour storyboard")

        self.assertEqual(session.id, "session-1")
        self.assertEqual(session.title, "Harbour storyboard")
        self.assertEqual(session.created_at, START)
        self.assertEqual(session.updated_at, START)
        self.assertIsNone(session.parent_id)
        self.assertIsNone(session.branch_from_message)
        self.assertEqual(store.get(session.id), session)

    def test_create_rejects_an_empty_title(self):
        store = build_store()

        with self.assertRaises(ValueError) as raised:
            store.create("   ")

        self.assertEqual(str(raised.exception), "session_empty_title")

    def test_get_and_list_reject_or_order_sessions(self):
        store = build_store()
        first = store.create("First")
        second = store.create("Second")

        self.assertEqual(store.get(second.id), second)
        self.assertEqual([session.id for session in store.list_sessions()], [first.id, second.id])
        with self.assertRaises(LookupError) as raised:
            store.get("missing")
        self.assertEqual(str(raised.exception), "session_not_found: missing")

    def test_rename_keeps_created_at_and_bumps_updated_at(self):
        store = build_store()
        created = store.create("Harbour storyboard")

        renamed = store.rename(created.id, "Harbour storyboard v2")

        self.assertEqual(renamed.title, "Harbour storyboard v2")
        self.assertEqual(renamed.created_at, created.created_at)
        self.assertGreater(renamed.updated_at, created.updated_at)
        self.assertEqual(store.get(created.id).title, "Harbour storyboard v2")

    def test_stop_sets_a_flag_that_is_idempotent(self):
        store = build_store()
        session = store.create("Harbour storyboard")

        self.assertFalse(store.is_stopped(session.id))
        store.stop(session.id)
        store.stop(session.id)

        self.assertTrue(store.is_stopped(session.id))

    def test_a_naive_clock_is_rejected(self):
        store = SessionStore(clock=lambda: datetime(2026, 1, 5, 9, 0))

        with self.assertRaises(ValueError) as raised:
            store.create("Harbour storyboard")

        self.assertIn("session_requires_timezone_aware_clock", str(raised.exception))


class SessionMessageTest(unittest.TestCase):
    def test_append_numbers_messages_from_one_and_preserves_content(self):
        store = build_store()
        session = store.create("Harbour storyboard")

        first = store.append_message(session.id, "user", "  Storyboard the harbour.  ")
        second = store.append_message(session.id, "assistant", "Beat one.\n\nBeat two.")

        self.assertEqual(first.seq, 1)
        self.assertEqual(second.seq, 2)
        self.assertEqual(second.content, "Beat one.\n\nBeat two.")
        self.assertEqual([message.role for message in store.messages(session.id)], ["user", "assistant"])

    def test_unknown_roles_and_blank_content_are_rejected(self):
        store = build_store()
        session = store.create("Harbour storyboard")

        with self.assertRaises(ValueError) as role_error:
            store.append_message(session.id, "narrator", "text")
        with self.assertRaises(ValueError) as content_error:
            store.append_message(session.id, "user", "   ")

        self.assertEqual(str(role_error.exception), "session_unknown_role: narrator")
        self.assertEqual(str(content_error.exception), "session_empty_message")

    def test_messages_are_a_snapshot_not_a_live_list(self):
        store = build_store()
        session = store.create("Harbour storyboard")
        store.append_message(session.id, "user", "Storyboard the harbour.")
        snapshot = store.messages(session.id)

        store.append_message(session.id, "assistant", "Beat one.")

        self.assertIsInstance(snapshot, tuple)
        self.assertEqual(len(snapshot), 1)


class SessionBranchTest(unittest.TestCase):
    def test_branch_copies_the_history_prefix_into_a_child_session(self):
        store = build_store()
        source = store.create("Harbour storyboard")
        store.append_message(source.id, "user", "Storyboard the harbour.")
        store.append_message(source.id, "assistant", "Beat one.")
        store.append_message(source.id, "user", "Add a second beat.")

        branch = store.branch(source.id, 2)

        self.assertEqual(branch.parent_id, source.id)
        self.assertEqual(branch.branch_from_message, 2)
        self.assertEqual(
            [(message.seq, message.role, message.content) for message in store.messages(branch.id)],
            [(1, "user", "Storyboard the harbour."), (2, "assistant", "Beat one.")],
        )
        store.append_message(branch.id, "assistant", "Beat two.")
        self.assertEqual(len(store.messages(source.id)), 3)
        self.assertEqual(len(store.messages(branch.id)), 3)

    def test_branch_from_zero_starts_with_an_empty_history(self):
        store = build_store()
        source = store.create("Harbour storyboard")
        store.append_message(source.id, "user", "Storyboard the harbour.")

        branch = store.branch(source.id, 0)

        self.assertIsNone(branch.branch_from_message)
        self.assertEqual(store.messages(branch.id), ())

    def test_branch_rejects_sequences_outside_the_history(self):
        store = build_store()
        source = store.create("Harbour storyboard")
        store.append_message(source.id, "user", "Storyboard the harbour.")

        with self.assertRaises(ValueError) as raised:
            store.branch(source.id, 2)

        self.assertEqual(str(raised.exception), "session_invalid_branch_seq: 2")

    def test_branch_rejects_an_unknown_source_session(self):
        store = build_store()

        with self.assertRaises(LookupError) as raised:
            store.branch("missing", 1)

        self.assertEqual(str(raised.exception), "session_not_found: missing")
