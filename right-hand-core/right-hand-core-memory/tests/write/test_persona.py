"""Behavior checks for L3 persona composition, versioning, caps, and the regeneration gate."""

import unittest
from datetime import UTC, datetime, timedelta

from write import atoms as atom_store
from write.atoms import MemoryAtom
from write.persona import (
    PERSONA_MAX_INTERVAL_SECONDS,
    PersonaRecord,
    persona,
    persona_due,
    rebuild_persona,
)

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


def store_atom(session, atom_id, content, *, kind="persona", priority=70, version=1, at=STAMP):
    atom_store.put(
        MemoryAtom(
            atom_id=atom_id,
            session_id=session,
            kind=kind,
            content=content,
            priority=priority,
            scene_name="studio",
            source_message_ids=(f"src-{atom_id}",),
            timestamps=(at.isoformat(),),
            version=version,
            created_at=at,
            updated_at=at,
        )
    )


class PersonaRebuildTest(unittest.TestCase):
    def test_rebuild_composes_persona_and_instruction_atoms_by_priority(self):
        session = "persona-compose"
        store_atom(session, "a-pref", "I prefer muted palettes", kind="persona", priority=66)
        store_atom(session, "a-rule", "Always export previews as PNG", kind="instruction", priority=92)
        store_atom(session, "a-event", "launch shipped yesterday", kind="episodic", priority=99)

        record = rebuild_persona(session, now=STAMP)

        self.assertIsInstance(record, PersonaRecord)
        self.assertEqual(record.version, 1)
        self.assertEqual(record.updated_at, STAMP)
        self.assertLess(record.content.index("Always export"), record.content.index("muted palettes"))
        self.assertNotIn("launch shipped", record.content)
        self.assertEqual(record.source_atom_versions, (("a-pref", 1), ("a-rule", 1)))

    def test_rebuild_versions_only_when_the_document_changes(self):
        session = "persona-version"
        store_atom(session, "a-pref", "I prefer muted palettes")
        first = rebuild_persona(session, now=STAMP)
        second = rebuild_persona(session, now=STAMP + timedelta(minutes=5))

        self.assertEqual(second.version, first.version)
        self.assertEqual(second.content, first.content)
        self.assertEqual(second.updated_at, STAMP + timedelta(minutes=5))

        store_atom(session, "a-new", "I live in Shanghai", priority=82, at=STAMP + timedelta(minutes=6))
        third = rebuild_persona(session, now=STAMP + timedelta(minutes=7))

        self.assertEqual(third.version, 2)
        self.assertIn("I live in Shanghai", third.content)
        self.assertEqual(persona(session), third)

    def test_char_cap_truncates_the_document_with_a_marker(self):
        session = "persona-cap"
        for index in range(6):
            store_atom(session, f"a-{index}", f"durable preference number {index} " * 8, priority=60 + index)

        record = rebuild_persona(session, now=STAMP, max_chars=160)

        self.assertLessEqual(len(record.content), 160)
        self.assertTrue(record.content.endswith("…[truncated]"))
        self.assertTrue(record.content.startswith("# Persona"))

    def test_rebuild_without_sources_drops_the_persona(self):
        session = "persona-drop"
        store_atom(session, "a-event", "launch shipped yesterday", kind="episodic")

        self.assertIsNone(rebuild_persona(session, now=STAMP))
        self.assertIsNone(persona(session))

        store_atom(session, "a-pref", "I prefer muted palettes")
        self.assertIsNotNone(rebuild_persona(session, now=STAMP))
        atom_store.remove(session, ["a-pref"])

        self.assertIsNone(rebuild_persona(session, now=STAMP))
        self.assertIsNone(persona(session))

    def test_invalid_cap_and_naive_timestamp_are_rejected(self):
        with self.assertRaises(ValueError):
            rebuild_persona("persona-invalid", max_chars=0)
        with self.assertRaises(ValueError):
            rebuild_persona("persona-invalid", now=datetime(2026, 3, 1, 9, 0))


class PersonaDueTest(unittest.TestCase):
    def test_cold_start_is_due_once_a_source_atom_exists(self):
        session = "persona-gate-cold"
        self.assertFalse(persona_due(session, now=STAMP))

        store_atom(session, "a-pref", "I prefer muted palettes")
        self.assertTrue(persona_due(session, now=STAMP))

        rebuild_persona(session, now=STAMP)
        self.assertFalse(persona_due(session, now=STAMP + timedelta(minutes=1), every_n=2))

    def test_new_atom_count_reaches_the_threshold(self):
        session = "persona-gate-count"
        store_atom(session, "a-pref", "I prefer muted palettes")
        rebuild_persona(session, now=STAMP)

        store_atom(session, "a-new", "I live in Shanghai", priority=82, at=STAMP + timedelta(minutes=5))
        self.assertFalse(persona_due(session, now=STAMP + timedelta(minutes=6), every_n=2))
        self.assertTrue(persona_due(session, now=STAMP + timedelta(minutes=6), every_n=1))

    def test_interval_elapsed_forces_regeneration_without_new_atoms(self):
        session = "persona-gate-interval"
        store_atom(session, "a-pref", "I prefer muted palettes")
        rebuilt_at = STAMP + timedelta(minutes=1)
        rebuild_persona(session, now=rebuilt_at)

        self.assertFalse(
            persona_due(session, now=rebuilt_at + timedelta(seconds=PERSONA_MAX_INTERVAL_SECONDS - 1))
        )
        self.assertTrue(
            persona_due(session, now=rebuilt_at + timedelta(seconds=PERSONA_MAX_INTERVAL_SECONDS))
        )

    def test_invalid_gate_parameters_are_rejected(self):
        with self.assertRaises(ValueError):
            persona_due("persona-gate-invalid", every_n=0)
        with self.assertRaises(ValueError):
            persona_due("persona-gate-invalid", interval_seconds=-1)


if __name__ == "__main__":
    unittest.main()
