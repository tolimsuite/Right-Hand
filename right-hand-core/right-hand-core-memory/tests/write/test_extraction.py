"""Behavior checks for optional LLM extraction, response validation, and deterministic fallback."""

import unittest
from datetime import UTC, datetime, timedelta

from write import atoms as atom_store
from write.consolidate import MAX_ATOM_CHARS, consolidate, extract_atoms
from write.extraction import (
    DEFAULT_MAX_MESSAGES,
    SCENE_FALLBACK,
    ExtractedMemory,
    ExtractionError,
    build_llm_extractor,
    sanitize_scene_name,
)
from write.store import MemoryEntry, append

STAMP = datetime(2026, 3, 1, 9, 0, tzinfo=UTC)


def entry(message_id, message, minutes=0, role="user"):
    return MemoryEntry(
        message=message,
        at=STAMP + timedelta(minutes=minutes),
        priority=50,
        message_id=message_id,
        role=role,
    )


class ExtractedMemoryContractTest(unittest.TestCase):
    def test_valid_memory_is_accepted(self):
        memory = ExtractedMemory(
            content="The user prefers muted palettes",
            kind="persona",
            priority=80,
            source_message_ids=("m00001",),
            scene_name="palette",
        )

        self.assertEqual(memory.scene_name, "palette")

    def test_invalid_memories_are_rejected(self):
        valid = {
            "content": "The user prefers muted palettes",
            "kind": "persona",
            "priority": 80,
            "source_message_ids": ("m00001",),
            "scene_name": "palette",
        }
        for overrides in (
            {"content": "   "},
            {"kind": "preference"},
            {"priority": 101},
            {"priority": -1},
            {"priority": True},
            {"priority": "80"},
            {"source_message_ids": ()},
            {"source_message_ids": ("",)},
            {"scene_name": " "},
        ):
            with self.subTest(overrides=overrides):
                with self.assertRaises(ValueError):
                    ExtractedMemory(**{**valid, **overrides})

    def test_scene_names_are_reduced_to_a_safe_label(self):
        self.assertEqual(sanitize_scene_name("  Poster Design / Launch "), "poster-design-launch")
        self.assertEqual(sanitize_scene_name("海报 设计"), "海报-设计")
        self.assertEqual(sanitize_scene_name("///"), SCENE_FALLBACK)
        self.assertEqual(len(sanitize_scene_name("a" * 200)), 64)


class ExtractorResponseTest(unittest.TestCase):
    def setUp(self):
        self.entries = [
            entry("m00001", "I prefer gradient brushes for posters"),
            entry("m00002", "Remember to always export previews as PNG", minutes=1),
        ]

    def extract(self, response, *, max_messages=DEFAULT_MAX_MESSAGES):
        prompts = []

        def runner(prompt):
            prompts.append(prompt)
            return response

        memories = build_llm_extractor(runner, max_messages=max_messages).extract(self.entries)
        return memories, prompts

    def test_json_array_is_parsed_and_sources_default_to_the_batch(self):
        response = (
            '[{"content": "The user prefers gradient brushes", "kind": "persona",'
            ' "priority": 82, "sceneName": "Poster Design"}]'
        )

        memories, prompts = self.extract(response)

        self.assertEqual(len(memories), 1)
        memory = memories[0]
        self.assertEqual(memory.content, "The user prefers gradient brushes")
        self.assertEqual(memory.kind, "persona")
        self.assertEqual(memory.priority, 82)
        self.assertEqual(memory.scene_name, "poster-design")
        self.assertEqual(memory.source_message_ids, ("m00001", "m00002"))
        self.assertIn("[m00001] user:", prompts[0])

    def test_code_fenced_and_wrapped_payloads_are_accepted(self):
        fenced, _ = self.extract(
            '```json\n[{"content": "user ships posters", "kind": "episodic",'
            ' "priority": 70, "sceneName": "poster", "sourceMessageIds": ["m00002"]}]\n```'
        )
        wrapped, _ = self.extract(
            '{"memories": [{"content": "user ships posters", "kind": "episodic",'
            ' "priority": 70, "sceneName": "poster", "sourceMessageIds": ["m00002"]}]}'
        )

        self.assertEqual(fenced[0].source_message_ids, ("m00002",))
        self.assertEqual(wrapped[0].content, "user ships posters")

    def test_long_content_is_left_to_materialization_for_clipping(self):
        memories, _ = self.extract(
            '[{"content": "user ' + "a" * 500 + '", "kind": "persona", "priority": 60, "sceneName": "long"}]'
        )

        self.assertGreater(len(memories[0].content), 400)

    def test_invalid_payloads_raise_the_extraction_error(self):
        responses = {
            "not json": "not json",
            "unknown source": '[{"content": "x", "kind": "persona", "priority": 60,'
            ' "sceneName": "s", "sourceMessageIds": ["m99999"]}]',
            "bad kind": '[{"content": "x", "kind": "preference", "priority": 60, "sceneName": "s"}]',
            "bad priority": '[{"content": "x", "kind": "persona", "priority": 400, "sceneName": "s"}]',
            "missing scene": '[{"content": "x", "kind": "persona", "priority": 60, "sceneName": ""}]',
            "not an array": '{"content": "x"}',
        }
        for name, response in responses.items():
            with self.subTest(name=name):
                with self.assertRaises(ExtractionError):
                    self.extract(response)

    def test_runner_failures_raise_the_extraction_error_with_the_cause(self):
        def runner(prompt):
            raise RuntimeError("gateway down")

        with self.assertRaises(ExtractionError) as raised:
            build_llm_extractor(runner).extract(self.entries)

        self.assertIn("gateway down", str(raised.exception))
        self.assertIsInstance(raised.exception.__cause__, RuntimeError)

    def test_oversized_batches_and_empty_batches_decline_without_a_prompt(self):
        oversized, prompts = self.extract("[]", max_messages=1)
        empty = build_llm_extractor(lambda prompt: "[]").extract([])

        self.assertIsNone(oversized)
        self.assertEqual(prompts, [])
        self.assertEqual(list(empty), [])


class FakeExtractor:
    def __init__(self, memories=None, error=None):
        self.memories = memories
        self.error = error
        self.calls = 0

    def extract(self, entries):
        self.calls += 1
        if self.error is not None:
            raise self.error
        return self.memories


class ConsolidationExtractorTest(unittest.TestCase):
    def test_llm_memories_replace_the_deterministic_extraction(self):
        session = "llm-consolidate"
        first = append(session, "I prefer gradient brushes for illustration work", at=STAMP)
        append(session, "ok", at=STAMP + timedelta(minutes=1))
        extractor = FakeExtractor(
            [
                ExtractedMemory(
                    content="The user prefers gradient brushes",
                    kind="persona",
                    priority=84,
                    source_message_ids=(first.message_id,),
                    scene_name="illustration",
                )
            ]
        )

        result = consolidate(session, now=STAMP + timedelta(minutes=2), extractor=extractor)

        self.assertEqual(extractor.calls, 1)
        self.assertEqual(len(result.written), 1)
        atom = result.written[0]
        self.assertEqual(atom.content, "The user prefers gradient brushes")
        self.assertEqual(atom.scene_name, "illustration")
        self.assertEqual(atom.source_message_ids, (first.message_id,))
        self.assertEqual(atom.timestamps, (STAMP.isoformat(),))

    def test_extractor_failure_falls_back_to_deterministic_extraction(self):
        session = "llm-fallback"
        append(session, "I prefer gradient brushes for illustration work", at=STAMP)
        extractor = FakeExtractor(error=ExtractionError("invalid extraction result"))

        result = consolidate(session, now=STAMP + timedelta(minutes=1), extractor=extractor)

        self.assertEqual(extractor.calls, 1)
        self.assertEqual(len(result.written), 1)
        self.assertEqual(result.written[0].content, "I prefer gradient brushes for illustration work")
        self.assertIn("persona", {atom.kind for atom in result.written})

    def test_extract_atoms_uses_the_injected_extractor(self):
        session = "llm-extract"
        first = append(session, "I prefer muted palettes for dashboards", at=STAMP)
        extractor = FakeExtractor(
            [
                ExtractedMemory(
                    content="The user prefers muted palettes",
                    kind="persona",
                    priority=75,
                    source_message_ids=(first.message_id,),
                )
            ]
        )

        atoms = extract_atoms(session, now=STAMP, extractor=extractor)

        self.assertEqual([atom.content for atom in atoms], ["The user prefers muted palettes"])

    def test_llm_content_is_clipped_when_materialized(self):
        session = "llm-clip"
        append(session, "I prefer gradient brushes for illustration work", at=STAMP)
        extractor = FakeExtractor(
            [
                ExtractedMemory(
                    content="x " * 300,
                    kind="episodic",
                    priority=70,
                    source_message_ids=("m00001",),
                )
            ]
        )

        result = consolidate(session, now=STAMP, extractor=extractor)

        self.assertEqual(len(result.written[0].content), MAX_ATOM_CHARS)
        self.assertTrue(result.written[0].content.endswith("…"))

    def test_duplicate_llm_memories_share_one_atom_and_keep_provenance(self):
        session = "llm-duplicates"
        first = append(session, "I prefer gradient brushes for illustration work", at=STAMP)
        second = append(session, "I still prefer gradient brushes for illustration work", at=STAMP)
        extractor = FakeExtractor(
            [
                ExtractedMemory(
                    content="The user prefers gradient brushes",
                    kind="persona",
                    priority=80,
                    source_message_ids=(first.message_id,),
                    scene_name="illustration",
                ),
                ExtractedMemory(
                    content="The user prefers gradient brushes",
                    kind="persona",
                    priority=80,
                    source_message_ids=(second.message_id,),
                    scene_name="illustration",
                ),
            ]
        )

        result = consolidate(session, now=STAMP + timedelta(minutes=1), extractor=extractor)

        self.assertEqual(len(result.written), 1)
        self.assertEqual(result.written[0].source_message_ids, (first.message_id,))

    def test_extractor_referencing_unknown_messages_is_rejected(self):
        session = "llm-unknown"
        append(session, "I prefer gradient brushes for illustration work", at=STAMP)
        extractor = FakeExtractor(
            [
                ExtractedMemory(
                    content="The user prefers gradient brushes",
                    kind="persona",
                    priority=75,
                    source_message_ids=("m99999",),
                )
            ]
        )

        with self.assertRaises(ValueError):
            consolidate(session, now=STAMP, extractor=extractor)

        self.assertEqual(atom_store.count(session), 0)

    def test_llm_memory_duplicating_an_existing_atom_is_skipped(self):
        session = "llm-dedupe"
        append(session, "I prefer muted palettes for dashboards", at=STAMP)
        extractor = FakeExtractor(
            [
                ExtractedMemory(
                    content="I prefer muted palettes for dashboards",
                    kind="persona",
                    priority=60,
                    source_message_ids=("m00001",),
                )
            ]
        )
        consolidate(session, now=STAMP + timedelta(minutes=1))
        appended = append(session, "I prefer muted palettes for dashboards", at=STAMP + timedelta(minutes=2))

        result = consolidate(
            session,
            now=STAMP + timedelta(minutes=3),
            extractor=FakeExtractor(
                [
                    ExtractedMemory(
                        content="I prefer muted palettes for dashboards",
                        kind="persona",
                        priority=60,
                        source_message_ids=(appended.message_id,),
                    )
                ]
            ),
        )

        self.assertEqual([decision.action for decision in result.decisions], ["skip"])
        self.assertEqual(result.written, ())


if __name__ == "__main__":
    unittest.main()
