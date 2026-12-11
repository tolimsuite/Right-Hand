"""Behavior checks for persona, scene navigation, and instruction system blocks."""

import unittest
from datetime import UTC, datetime

from context.assemble import DEFAULT_CONTEXT_BUDGET, assemble, prepend_context, system_context
from write import atoms as atom_store
from write.atoms import MemoryAtom
from write.persona import rebuild_persona
from write.scenes import rebuild_scenes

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


class PersonaChannelTest(unittest.TestCase):
    def test_system_channel_orders_persona_scene_navigation_and_instructions(self):
        session = "channels-persona"
        store_atom(session, "a-pref", "Pragmatic illustrator who prefers muted palettes", kind="persona", priority=82)
        store_atom(session, "a-rule", "Always export canvas previews as PNG", kind="instruction", priority=92)
        store_atom(session, "a-event", "Poster launch completed yesterday", scene="launch", priority=72)
        rebuild_scenes(session, now=STAMP)
        rebuild_persona(session, now=STAMP)

        system = system_context(session)

        self.assertIn("<user-persona>", system)
        self.assertIn("muted palettes", system)
        self.assertIn("scenes/studio.md", system)
        self.assertIn("scenes/launch.md", system)
        self.assertIn("Poster launch completed yesterday", system)
        self.assertIn("<memory-instructions>", system)
        self.assertIn("[instruction] Always export canvas previews as PNG", system)
        self.assertLess(system.index("<user-persona>"), system.index("<memory-scenes>"))
        self.assertLess(system.index("<memory-scenes>"), system.index("<memory-instructions>"))

    def test_assemble_keeps_retrieval_hits_volatile_and_persona_stable(self):
        session = "channels-two-channel"
        store_atom(session, "a-pref", "Pragmatic illustrator who prefers muted palettes", kind="persona", priority=82)
        store_atom(session, "a-event", "Poster launch completed yesterday with gradient brushes", priority=72)
        rebuild_scenes(session, now=STAMP)
        rebuild_persona(session, now=STAMP)

        prepend, system = assemble(session, "gradient brushes poster")

        self.assertIn("<recalled-memory>", prepend)
        self.assertIn("gradient brushes", prepend)
        self.assertNotIn("<user-persona>", prepend)
        self.assertIn("<user-persona>", system)
        self.assertIn("scenes/studio.md", system)
        self.assertIn("reference material", system)
        self.assertLessEqual(len(prepend), DEFAULT_CONTEXT_BUDGET.max_total_chars)
        self.assertLessEqual(len(system), DEFAULT_CONTEXT_BUDGET.max_total_chars)

    def test_prepend_context_remains_unchanged_for_volatile_hits(self):
        session = "channels-prepend-only"
        store_atom(session, "a-event", "Poster launch completed yesterday with gradient brushes")

        block = prepend_context(session, "gradient brushes")

        self.assertTrue(block.startswith("<recalled-memory>"))
        self.assertIn("[episodic|studio]", block)
        self.assertNotIn("<memory-scenes>", block)


if __name__ == "__main__":
    unittest.main()
