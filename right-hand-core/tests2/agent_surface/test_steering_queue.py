"""Behavior checks for the per-session steering queue and its graph helper."""

import unittest
from datetime import UTC, datetime, timedelta

from steering.apply import STEER_NOTES_KEY, apply_steering
from steering.queue import SessionRunQueue, SteerNote

START = datetime(2026, 1, 5, 9, 0, tzinfo=UTC)


class FixedClock:
    def __init__(self, start: datetime) -> None:
        self._current = start

    def __call__(self) -> datetime:
        current = self._current
        self._current += timedelta(seconds=30)
        return current


def build_queue() -> SessionRunQueue:
    return SessionRunQueue(clock=FixedClock(START))


class SessionRunQueueTest(unittest.TestCase):
    def test_enqueue_keeps_notes_in_order_until_drained(self):
        queue = build_queue()

        first = queue.enqueue("session-1", "Keep the harbour calm.")
        second = queue.enqueue("session-1", "  Add a lighthouse.  ")

        self.assertEqual(first.text, "Keep the harbour calm.")
        self.assertEqual(second.text, "Add a lighthouse.")
        self.assertEqual([note.text for note in queue.pending("session-1")], [first.text, second.text])
        drained = queue.drain("session-1")
        self.assertEqual([note.text for note in drained], [first.text, second.text])
        self.assertEqual(queue.drain("session-1"), [])

    def test_cancel_clears_pending_notes_and_reports_the_count(self):
        queue = build_queue()
        queue.enqueue("session-1", "First note.")
        queue.enqueue("session-1", "Second note.")

        cleared = queue.cancel("session-1")

        self.assertEqual(cleared, 2)
        self.assertEqual(queue.pending("session-1"), ())
        self.assertEqual(queue.cancel("session-1"), 0)

    def test_drain_is_scoped_to_one_session(self):
        queue = build_queue()
        queue.enqueue("session-1", "First note.")
        queue.enqueue("session-2", "Second note.")

        self.assertEqual([note.text for note in queue.drain("session-1")], ["First note."])
        self.assertEqual([note.text for note in queue.pending("session-2")], ["Second note."])

    def test_blank_text_and_session_ids_are_rejected(self):
        queue = build_queue()

        with self.assertRaises(ValueError) as text_error:
            queue.enqueue("session-1", "  ")
        with self.assertRaises(ValueError) as session_error:
            queue.enqueue("  ", "Keep the harbour calm.")

        self.assertEqual(str(text_error.exception), "steer_empty_text")
        self.assertEqual(str(session_error.exception), "steer_empty_session_id")

    def test_a_naive_clock_is_rejected(self):
        queue = SessionRunQueue(clock=lambda: datetime(2026, 1, 5, 9, 0))

        with self.assertRaises(ValueError) as raised:
            queue.enqueue("session-1", "Keep the harbour calm.")

        self.assertIn("steer_requires_timezone_aware_clock", str(raised.exception))


class ApplySteeringTest(unittest.TestCase):
    def test_notes_are_merged_into_prompt_context_after_the_request(self):
        state = {
            "prompt": "Storyboard the harbour.",
            STEER_NOTES_KEY: [SteerNote(text="Keep the harbour calm.", at=START), "Add a lighthouse."],
        }

        merged = apply_steering(state)

        self.assertEqual(set(merged), {"prompt"})
        self.assertEqual(
            merged["prompt"],
            "Storyboard the harbour.\n\n# Steering\n- Keep the harbour calm.\n- Add a lighthouse.",
        )

    def test_no_notes_leaves_the_state_unchanged(self):
        self.assertEqual(apply_steering({"prompt": "Storyboard the harbour."}), {})
        self.assertEqual(
            apply_steering({"prompt": "Storyboard the harbour.", STEER_NOTES_KEY: ["   "]}),
            {},
        )

    def test_notes_without_a_prompt_are_rejected(self):
        with self.assertRaises(ValueError) as raised:
            apply_steering({STEER_NOTES_KEY: ["Keep the harbour calm."]})

        self.assertEqual(str(raised.exception), "steer_missing_prompt")

    def test_unknown_note_shapes_are_rejected(self):
        with self.assertRaises(ValueError) as raised:
            apply_steering({"prompt": "Storyboard the harbour.", STEER_NOTES_KEY: [42]})

        self.assertIn("steer_invalid_note", str(raised.exception))
