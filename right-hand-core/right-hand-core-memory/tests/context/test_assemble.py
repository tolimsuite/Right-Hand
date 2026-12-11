"""Behavior checks for two-channel context assembly and truncation."""

import unittest
from datetime import UTC, datetime

from context.assemble import (
    DEFAULT_CONTEXT_BUDGET,
    TRUNCATION_MARKER,
    assemble,
    prepend_context,
    system_context,
)
from context.assemble import ContextBudget
from write import atoms as atom_store
from write.atoms import MemoryAtom
from write.store import append

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


def store_atom(session, atom_id, content, *, kind="episodic", priority=70, scene="studio"):
    atom_store.put(
        MemoryAtom(
            atom_id=atom_id,
            session_id=session,
            kind=kind,
            content=content,
            priority=priority,
            scene_name=scene,
            source_message_ids=(f"src-{atom_id}",),
            timestamps=(STAMP.isoformat(),),
            version=1,
            created_at=STAMP,
            updated_at=STAMP,
        )
    )


class AssemblyTest(unittest.TestCase):
    def test_volatile_hits_prepend_while_profile_stays_in_system(self):
        session = "context-channels"
        store_atom(
            session,
            "a-profile",
            "Pragmatic illustrator who prefers muted palettes",
            kind="persona",
            priority=82,
        )
        store_atom(session, "a-event", "Poster launch completed yesterday with gradient brushes", priority=72)

        prepend, system = assemble(session, "gradient brushes poster")

        self.assertIn("<recalled-memory>", prepend)
        self.assertIn("gradient brushes", prepend)
        self.assertNotIn("muted palettes", prepend)
        self.assertIn("<memory-profile>", system)
        self.assertIn("[persona]", system)
        self.assertIn("muted palettes", system)
        self.assertIn("<memory-scenes>", system)
        self.assertIn("reference material", system)

    def test_system_context_is_stable_across_turns(self):
        session = "context-stable"
        store_atom(session, "a-profile", "Pragmatic illustrator who prefers muted palettes", kind="persona")

        first = system_context(session)
        second = system_context(session)

        self.assertEqual(first, second)

    def test_long_hits_carry_the_truncation_marker_within_budget(self):
        session = "context-truncate"
        store_atom(session, "a-long", "gradient brushes " * 60)

        prepend, _system = assemble(session, "gradient brushes")

        self.assertIn(TRUNCATION_MARKER, prepend)
        self.assertLessEqual(len(prepend), DEFAULT_CONTEXT_BUDGET.max_total_chars)
        self.assertTrue(prepend.endswith("</recalled-memory>"))

    def test_total_budget_drops_extra_lines(self):
        session = "context-total-budget"
        store_atom(session, "a-1", "gradient brushes for poster layouts")
        store_atom(session, "a-2", "gradient brushes for editorial covers")
        budget = ContextBudget(max_chars_per_memory=60, max_total_chars=120)

        block = prepend_context(session, "gradient brushes", budget=budget)

        self.assertLessEqual(len(block), budget.max_total_chars)
        self.assertIn("gradient brushes", block)

    def test_assemble_falls_back_to_recent_l0_messages(self):
        session = "context-l0"
        append(session, "worked on the gradient brushes tutorial", at=STAMP)

        prepend, system = assemble(session, "gradient brushes")

        self.assertIn("worked on the gradient brushes tutorial", prepend)
        self.assertIn("reference material", system)

    def test_empty_session_returns_empty_channels(self):
        self.assertEqual(assemble("context-empty", "gradient brushes"), ("", ""))

    def test_system_profile_excludes_episodic_atoms(self):
        session = "context-episodic-only"
        store_atom(session, "a-event", "Poster launch completed yesterday")

        system = system_context(session)

        self.assertIn("<memory-scenes>", system)
        self.assertNotIn("[episodic]", system)


if __name__ == "__main__":
    unittest.main()
