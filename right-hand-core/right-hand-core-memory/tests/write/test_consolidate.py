"""Behavior checks for L1 atom extraction and dedup decisions."""

import unittest
from datetime import UTC, datetime, timedelta

from write import atoms as atom_store
from write.consolidate import (
    DedupDecision,
    apply_decision,
    consolidate,
    dedupe,
    extract_atoms,
    should_consolidate,
)
from write.store import append

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


def make_atom(
    atom_id,
    content,
    *,
    session="dedupe",
    kind="episodic",
    priority=70,
    timestamps=None,
    scene="studio",
):
    stamp = STAMP.isoformat()
    return atom_store.MemoryAtom(
        atom_id=atom_id,
        session_id=session,
        kind=kind,
        content=content,
        priority=priority,
        scene_name=scene,
        source_message_ids=(f"src-{atom_id}",),
        timestamps=(stamp,) if timestamps is None else timestamps,
        version=1,
        created_at=STAMP,
        updated_at=STAMP,
    )


class ExtractionTest(unittest.TestCase):
    def test_extracted_atoms_carry_kind_priority_sources_and_timeline(self):
        session = "extract-fields"
        persona_entry = append(
            session, "I prefer gradient brushes for illustration work", priority=60, at=STAMP
        )
        instruction_entry = append(
            session,
            "Always export canvas previews as PNG at 2x scale",
            priority=70,
            at=STAMP + timedelta(minutes=5),
        )
        episodic_entry = append(
            session,
            "Yesterday we finished the onboarding poster for the launch",
            priority=55,
            at=STAMP + timedelta(minutes=9),
        )

        extracted = extract_atoms(session, now=STAMP + timedelta(minutes=10))

        self.assertEqual(len(extracted), 3)
        by_kind = {atom.kind: atom for atom in extracted}
        self.assertEqual(set(by_kind), {"persona", "instruction", "episodic"})
        for atom in extracted:
            self.assertEqual(atom.version, 1)
            self.assertGreaterEqual(atom.priority, 0)
            self.assertLessEqual(atom.priority, 100)
            self.assertTrue(atom.scene_name)
            self.assertTrue(atom.source_message_ids)
            self.assertTrue(atom.timestamps)
        self.assertEqual(by_kind["instruction"].priority, 94)
        self.assertEqual(by_kind["instruction"].source_message_ids, (instruction_entry.message_id,))
        self.assertEqual(by_kind["instruction"].timestamps, ((STAMP + timedelta(minutes=5)).isoformat(),))
        self.assertEqual(by_kind["persona"].source_message_ids, (persona_entry.message_id,))
        self.assertEqual(by_kind["episodic"].source_message_ids, (episodic_entry.message_id,))

    def test_extraction_is_repeatable_until_consolidation_consumes_the_batch(self):
        session = "extract-repeatable"
        append(session, "I prefer gradient brushes for illustration work", at=STAMP)

        first = extract_atoms(session, now=STAMP)
        second = extract_atoms(session, now=STAMP)

        self.assertEqual([atom.atom_id for atom in first], [atom.atom_id for atom in second])
        self.assertEqual([atom.content for atom in first], [atom.content for atom in second])

    def test_trivial_and_low_value_messages_produce_no_atoms(self):
        session = "extract-trivial"
        append(session, "ok", at=STAMP)
        append(session, "just some words about nothing in particular", at=STAMP)

        self.assertEqual(extract_atoms(session, now=STAMP), [])

    def test_consolidation_triggers_on_turn_count_and_idle_gap(self):
        turn_session = "trigger-turn"
        for round_index in range(5):
            append(turn_session, f"round {round_index} of the canvas review", at=STAMP)
        self.assertTrue(should_consolidate(turn_session, now=STAMP))

        idle_session = "trigger-idle"
        append(idle_session, "scheduled a review meeting with the team", at=STAMP)
        self.assertFalse(should_consolidate(idle_session, now=STAMP + timedelta(seconds=10)))
        self.assertTrue(should_consolidate(idle_session, now=STAMP + timedelta(seconds=31)))

        consolidate(idle_session, now=STAMP + timedelta(seconds=31))
        self.assertFalse(should_consolidate(idle_session, now=STAMP + timedelta(seconds=31)))


class DedupeTest(unittest.TestCase):
    def test_near_duplicate_keeps_the_better_priority_atom(self):
        candidate = make_atom(
            "a-1", "I prefer gradient brushes for illustration work", kind="persona", priority=70
        )
        new_atom = make_atom(
            "a-2", "I prefer gradient brushes for illustration work", kind="persona", priority=66
        )

        decision = dedupe([candidate], new_atom)

        self.assertEqual(decision.action, "skip")
        self.assertEqual(decision.target_ids, ("a-1",))
        self.assertFalse(decision.degraded)

    def test_refined_newer_atom_updates_the_candidate(self):
        candidate = make_atom("a-1", "I prefer dark mode for the editor", kind="persona", priority=66, scene="ui")
        new_atom = make_atom(
            "a-2",
            "I prefer dark mode for the editor and terminal panels",
            kind="persona",
            priority=68,
            scene="ui",
            timestamps=((STAMP + timedelta(hours=1)).isoformat(),),
        )

        decision = dedupe([candidate], new_atom)

        self.assertEqual(decision.action, "update")
        self.assertEqual(decision.target_ids, ("a-1",))
        self.assertEqual(decision.content, new_atom.content)
        self.assertEqual(decision.kind, "persona")
        self.assertEqual(decision.priority, 73)
        self.assertEqual(len(decision.timestamps), 2)

    def test_complementary_older_atom_merges_instead_of_overwriting(self):
        candidate = make_atom(
            "a-1",
            "gradient brushes and poster layouts for the launch",
            priority=70,
            scene="poster",
            timestamps=((STAMP + timedelta(hours=2)).isoformat(),),
        )
        new_atom = make_atom(
            "a-2",
            "gradient brushes and typography for the launch poster",
            priority=68,
            scene="poster",
            timestamps=(STAMP.isoformat(),),
        )

        decision = dedupe([candidate], new_atom)

        self.assertEqual(decision.action, "merge")
        self.assertEqual(decision.target_ids, ("a-1",))
        self.assertIn("typography", decision.content)
        self.assertIn("layouts", decision.content)
        self.assertEqual(decision.priority, 75)
        self.assertEqual(decision.timestamps, (STAMP.isoformat(), (STAMP + timedelta(hours=2)).isoformat()))

    def test_complementary_newer_atom_merges_to_keep_detail(self):
        candidate = make_atom(
            "a-1", "gradient brushes and poster layouts for the launch", priority=70, scene="poster"
        )
        new_atom = make_atom(
            "a-2",
            "gradient brushes and typography for the launch poster",
            priority=68,
            scene="poster",
            timestamps=((STAMP + timedelta(hours=1)).isoformat(),),
        )

        decision = dedupe([candidate], new_atom)

        self.assertEqual(decision.action, "merge")
        self.assertIn("typography", decision.content)
        self.assertIn("layouts", decision.content)

    def test_contradicting_atom_stores_separately(self):
        candidate = make_atom("a-1", "I like dark mode themes", kind="persona", priority=70)
        new_atom = make_atom(
            "a-2",
            "I do not like dark mode themes",
            kind="persona",
            priority=70,
            timestamps=((STAMP + timedelta(hours=1)).isoformat(),),
        )

        decision = dedupe([candidate], new_atom)

        self.assertEqual(decision.action, "store")
        self.assertEqual(decision.target_ids, ())

    def test_unavailable_similarity_degrades_to_store(self):
        atom = make_atom("a-1", "gradient brushes for poster work")

        degraded = dedupe(None, atom)
        empty = dedupe([], atom)
        embeddable = make_atom("a-2", "??? !!!")
        no_terms = dedupe([atom], embeddable)

        self.assertEqual((degraded.action, degraded.degraded), ("store", True))
        self.assertEqual((empty.action, empty.degraded), ("store", False))
        self.assertEqual((no_terms.action, no_terms.degraded), ("store", True))

    def test_update_decision_keeps_a_monotonic_version(self):
        session = "dedupe-version"
        candidate = make_atom(
            "a-1", "I prefer dark mode for the editor", kind="persona", priority=66, session=session
        )
        atom_store.put(candidate)
        new_atom = make_atom(
            "a-2",
            "I prefer dark mode for the editor and terminal",
            kind="persona",
            priority=68,
            session=session,
        )
        decision = DedupDecision(
            action="update",
            target_ids=("a-1",),
            content=new_atom.content,
            kind="persona",
            priority=73,
            timestamps=(STAMP.isoformat(), (STAMP + timedelta(minutes=5)).isoformat()),
        )

        stored = apply_decision(session, new_atom, decision, now=STAMP + timedelta(minutes=6))

        self.assertIsNotNone(stored)
        self.assertEqual(stored.version, 2)
        self.assertIsNone(atom_store.get(session, "a-1"))
        self.assertEqual(atom_store.count(session), 1)

    def test_skip_decision_writes_nothing(self):
        session = "dedupe-skip"
        atom = make_atom("a-1", "gradient brushes for poster work", session=session)
        atom_store.put(atom)

        stored = apply_decision(session, atom, DedupDecision(action="skip", target_ids=("a-1",)))

        self.assertIsNone(stored)
        self.assertEqual(atom_store.count(session), 1)


class ConsolidationTest(unittest.TestCase):
    def test_consolidate_stores_then_versions_refinements(self):
        session = "consolidate-e2e"
        append(session, "I prefer gradient brushes for illustration work", priority=60, at=STAMP)

        first = consolidate(session, now=STAMP + timedelta(minutes=1))

        self.assertEqual([decision.action for decision in first.decisions], ["store"])
        self.assertEqual(atom_store.count(session), 1)
        self.assertEqual(first.written[0].version, 1)

        append(
            session,
            "I prefer gradient brushes for illustration work across poster projects",
            priority=60,
            at=STAMP + timedelta(minutes=2),
        )
        second = consolidate(session, now=STAMP + timedelta(minutes=3))

        self.assertEqual([decision.action for decision in second.decisions], ["update"])
        self.assertEqual(atom_store.count(session), 1)
        self.assertEqual(atom_store.listed(session)[0].version, 2)

        third = consolidate(session, now=STAMP + timedelta(minutes=4))

        self.assertEqual(third.decisions, ())
        self.assertEqual(atom_store.listed(session)[0].version, 2)


if __name__ == "__main__":
    unittest.main()
