"""Behavior checks for two-channel context assembly and truncation."""

import unittest
from datetime import UTC, datetime

from context.assemble import (
    DEFAULT_CONTEXT_BUDGET,
    SCENE_URI_PREFIX,
    TRUNCATION_MARKER,
    assemble,
    format_activity_range,
    prepend_context,
    system_context,
)
from context.assemble import ContextBudget
from write import atoms as atom_store
from write.atoms import MemoryAtom
from write.scenes import rebuild_scenes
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


class ActivityRangeTest(unittest.TestCase):
    def test_activity_range_formats_the_utc_span(self):
        stamp = "2026-03-01T09:00:00+00:00"
        later = "2026-03-03T10:30:00+00:00"

        self.assertEqual(format_activity_range([later, stamp]), "2026-03-01T09:00Z → 2026-03-03T10:30Z")
        self.assertEqual(format_activity_range([stamp]), "2026-03-01T09:00Z → 2026-03-01T09:00Z")
        self.assertEqual(format_activity_range([]), "")

    def test_activity_range_normalizes_offsets_to_utc(self):
        self.assertEqual(
            format_activity_range(["2026-03-01T17:00:00+08:00"]),
            "2026-03-01T09:00Z → 2026-03-01T09:00Z",
        )

    def test_system_context_carries_the_activity_line(self):
        session = "activity-line"
        store_atom(session, "a-early", "gradient brushes kickoff")
        store_atom(session, "a-late", "gradient brushes review")

        system = system_context(session)

        self.assertIn("<memory-activity>", system)
        self.assertIn("- Activity: 2026-03-01T09:00Z → 2026-03-01T09:00Z", system)


class SceneHeatTest(unittest.TestCase):
    def test_scene_lines_carry_heat_count_priority_and_a_readable_path(self):
        session = "scene-heat"
        store_atom(session, "a-1", "gradient brushes for posters", scene="studio", priority=72)
        store_atom(session, "a-2", "muted palettes for editors", scene="studio", priority=66)
        store_atom(session, "a-3", "launch shipped yesterday", scene="launch", priority=80)
        rebuild_scenes(session, now=STAMP)

        system = system_context(session)

        self.assertIn(f"- {SCENE_URI_PREFIX}scenes/launch.md (heat: 1 atoms, priority 80,", system)
        self.assertIn(f"- {SCENE_URI_PREFIX}scenes/studio.md (heat: 2 atoms, priority 72,", system)


if __name__ == "__main__":
    unittest.main()
