"""Behavior checks for L1 atom extraction and dedup decisions."""

import unittest
from datetime import UTC, datetime, timedelta

from write import atoms as atom_store
from write.consolidate import (
    DEFAULT_CONFLICT_DECIDER,
    ConflictDecider,
    DefaultConflictDecider,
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

    def test_negation_flip_stores_even_at_the_similarity_skip_threshold(self):
        candidate = make_atom("a-1", "gradient brushes for poster layout exports in studio", priority=70)
        new_atom = make_atom(
            "a-2",
            "not gradient brushes for poster layout exports in studio",
            priority=70,
            timestamps=((STAMP + timedelta(hours=1)).isoformat(),),
        )

        decision = dedupe([candidate], new_atom)

        self.assertEqual(decision.action, "store")

    def test_refinement_above_the_skip_threshold_updates_instead_of_skipping(self):
        candidate = make_atom("a-1", "gradient brushes for poster layout exports in studio", priority=70)
        new_atom = make_atom(
            "a-2",
            "gradient brushes for poster layout exports in studio and terminal",
            priority=70,
            timestamps=((STAMP + timedelta(hours=1)).isoformat(),),
        )

        decision = dedupe([candidate], new_atom)

        self.assertEqual(decision.action, "update")
        self.assertEqual(decision.content, new_atom.content)

    def test_update_keeps_the_target_provenance_and_timeline(self):
        session = "dedupe-provenance"
        candidate = make_atom(
            "a-1", "gradient brushes for poster layout exports in studio", priority=70, session=session
        )
        atom_store.put(candidate)
        new_atom = make_atom(
            "a-2",
            "gradient brushes for poster layout exports in studio and terminal",
            priority=70,
            session=session,
            timestamps=((STAMP + timedelta(hours=1)).isoformat(),),
        )
        decision = dedupe([candidate], new_atom)

        stored = apply_decision(session, new_atom, decision, now=STAMP + timedelta(hours=2))

        self.assertEqual(stored.version, 2)
        self.assertEqual(set(stored.source_message_ids), {"src-a-1", "src-a-2"})
        self.assertEqual(
            set(stored.timestamps),
            {STAMP.isoformat(), (STAMP + timedelta(hours=1)).isoformat()},
        )

    def test_reinforced_priority_saturates_at_the_upper_bound(self):
        candidate = make_atom("a-1", "I love gradient brushes", kind="persona", priority=98)
        new_atom = make_atom(
            "a-2",
            "I love gradient brushes and poster palettes",
            kind="persona",
            priority=98,
            timestamps=((STAMP + timedelta(hours=1)).isoformat(),),
        )

        decision = dedupe([candidate], new_atom)

        self.assertEqual(decision.action, "update")
        self.assertEqual(decision.priority, 100)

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


class RecordingDecider(ConflictDecider):
    def __init__(self, actions):
        self.actions = list(actions)
        self.calls = []

    def decide(self, candidates, new_atom):
        self.calls.append((tuple(candidate.atom_id for candidate in candidates), new_atom.atom_id))
        action = self.actions.pop(0) if self.actions else "store"
        target_ids = tuple(candidate.atom_id for candidate in candidates)
        if action == "store" or not target_ids:
            return DedupDecision(action="store")
        if action == "skip":
            return DedupDecision(action="skip", target_ids=target_ids[:1])
        return DedupDecision(
            action=action,
            target_ids=target_ids if action == "merge" else target_ids[:1],
            content=new_atom.content,
            kind=new_atom.kind,
            priority=new_atom.priority,
            timestamps=new_atom.timestamps,
        )


class ConflictGateTest(unittest.TestCase):
    def test_default_decider_matches_dedupe_exactly(self):
        candidate = make_atom("a-1", "I prefer gradient brushes for illustration work", kind="persona", priority=70)
        new_atom = make_atom("a-2", "I prefer gradient brushes for illustration work", kind="persona", priority=66)
        decider = DefaultConflictDecider()

        self.assertEqual(decider.decide([candidate], new_atom), dedupe([candidate], new_atom))
        self.assertEqual(decider.decide(None, new_atom), dedupe(None, new_atom))

    def test_implicit_and_explicit_default_deciders_decide_identically(self):
        results = []
        for session in ("gate-implicit", "gate-explicit"):
            append(session, "Always export canvas previews as PNG at 2x scale", priority=70, at=STAMP)
            decider = None if session == "gate-implicit" else DEFAULT_CONFLICT_DECIDER
            results.append(consolidate(session, decider=decider, now=STAMP + timedelta(minutes=1)))
        implicit, explicit = results

        self.assertTrue(implicit.decisions)
        self.assertEqual(implicit.decisions, explicit.decisions)
        self.assertEqual(
            [(atom.atom_id, atom.version) for atom in implicit.written],
            [(atom.atom_id, atom.version) for atom in explicit.written],
        )

    def test_injected_store_decision_overrides_a_default_skip(self):
        session = "gate-store"
        existing = make_atom(
            "a-1", "I prefer gradient brushes for illustration work", kind="persona", priority=70, session=session
        )
        atom_store.put(existing)
        append(session, "I prefer gradient brushes for illustration work", priority=70, at=STAMP)
        decider = RecordingDecider(["store"])

        result = consolidate(session, decider=decider, now=STAMP + timedelta(minutes=1))

        self.assertEqual([decision.action for decision in result.decisions], ["store"])
        self.assertEqual(atom_store.count(session), 2)
        self.assertEqual(decider.calls[0][0], ("a-1",))
        duplicate = make_atom(
            "a-3", "I prefer gradient brushes for illustration work", kind="persona", priority=70, session=session
        )
        self.assertEqual(dedupe([existing], duplicate).action, "skip")

    def test_injected_update_decision_versions_the_target(self):
        session = "gate-update"
        atom_store.put(
            make_atom("a-1", "I prefer dark mode for the editor", kind="persona", priority=66, session=session)
        )
        append(session, "I prefer dark mode for the editor and terminal panels", priority=68, at=STAMP)

        result = consolidate(session, decider=RecordingDecider(["update"]), now=STAMP + timedelta(minutes=5))

        stored = atom_store.listed(session)
        self.assertEqual([decision.action for decision in result.decisions], ["update"])
        self.assertEqual(len(stored), 1)
        self.assertEqual(stored[0].version, 2)
        self.assertIn("terminal panels", stored[0].content)

    def test_injected_merge_decision_folds_every_candidate(self):
        session = "gate-merge"
        atom_store.put(make_atom("a-1", "gradient brushes", session=session))
        atom_store.put(make_atom("a-2", "poster layouts", session=session))
        append(session, "decided gradient brushes and poster layouts", at=STAMP)
        decider = RecordingDecider(["merge"])

        result = consolidate(session, decider=decider, now=STAMP + timedelta(minutes=5))

        stored = atom_store.listed(session)
        self.assertEqual([decision.action for decision in result.decisions], ["merge"])
        self.assertEqual(set(decider.calls[0][0]), {"a-1", "a-2"})
        self.assertEqual(len(stored), 1)
        self.assertEqual(stored[0].version, 2)

    def test_injected_skip_decision_writes_nothing_and_consumes_the_batch(self):
        session = "gate-skip"
        atom_store.put(make_atom("a-1", "gradient brushes for poster work", session=session))
        append(session, "Remember to keep gradient brushes for poster work and covers", at=STAMP)

        result = consolidate(session, decider=RecordingDecider(["skip"]), now=STAMP + timedelta(minutes=1))
        repeated = consolidate(session, decider=RecordingDecider(["store"]), now=STAMP + timedelta(minutes=2))

        self.assertEqual(result.written, ())
        self.assertEqual([decision.action for decision in result.decisions], ["skip"])
        self.assertEqual(atom_store.count(session), 1)
        self.assertEqual(repeated.decisions, ())


if __name__ == "__main__":
    unittest.main()
