"""Behavior checks for the in-memory agent-to-agent mailbox bus."""

import unittest
from datetime import UTC, datetime, timedelta

from teams.bus import A2ABus

START = datetime(2026, 1, 5, 9, 0, tzinfo=UTC)


class FixedClock:
    def __init__(self, start: datetime) -> None:
        self._current = start

    def __call__(self) -> datetime:
        current = self._current
        self._current += timedelta(seconds=15)
        return current


def build_bus(*members: str) -> A2ABus:
    return A2ABus(members=members or None, clock=FixedClock(START))


class A2ABusTest(unittest.TestCase):
    def test_send_delivers_to_the_recipient_mailbox_only(self):
        bus = build_bus("director", "writer", "designer")

        bus.send("director", "writer", "Draft the opening beat.")

        self.assertEqual(
            [(message.sender, message.text) for message in bus.pending("writer")],
            [("director", "Draft the opening beat.")],
        )
        self.assertEqual(bus.pending("designer"), ())

    def test_drain_returns_messages_in_order_and_clears_the_mailbox(self):
        bus = build_bus("director", "writer")
        bus.send("director", "writer", "First message.")
        bus.send("director", "writer", "Second message.")

        drained = bus.drain("writer")

        self.assertEqual([message.text for message in drained], ["First message.", "Second message."])
        self.assertEqual(bus.drain("writer"), [])

    def test_messages_carry_clock_timestamps(self):
        bus = build_bus("director", "writer")

        message = bus.send("director", "writer", "Draft the opening beat.")

        self.assertEqual(message.at, START)
        self.assertEqual(message.recipient, "writer")

    def test_unknown_members_are_rejected_when_membership_is_enforced(self):
        bus = build_bus("director", "writer")

        with self.assertRaises(LookupError) as send_error:
            bus.send("director", "designer", "Draft the opening beat.")
        with self.assertRaises(LookupError) as drain_error:
            bus.drain("designer")

        self.assertEqual(str(send_error.exception), "a2a_unknown_member: designer")
        self.assertEqual(str(drain_error.exception), "a2a_unknown_member: designer")

    def test_empty_messages_and_names_are_rejected(self):
        bus = build_bus()

        with self.assertRaises(ValueError) as message_error:
            bus.send("director", "writer", "   ")
        with self.assertRaises(ValueError) as sender_error:
            bus.send("  ", "writer", "Draft the opening beat.")

        self.assertEqual(str(message_error.exception), "a2a_empty_message")
        self.assertEqual(str(sender_error.exception), "a2a_empty_member")
