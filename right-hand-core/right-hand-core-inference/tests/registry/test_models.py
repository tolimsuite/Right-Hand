"""Behavior checks for the model capability registry."""

import unittest

from config.settings import Settings
from registry.models import ModelEntry, ModelRegistry, default_registry, load_models


class LoadModelsTest(unittest.TestCase):
    def test_parses_entries_with_and_without_a_base_url(self):
        entries = load_models(
            '[{"id": "text-1", "capability": "llm", "base_url": "http://llm.test/v1"},'
            ' {"id": "vector-1", "capability": "embedding"}]'
        )

        self.assertEqual(
            entries,
            (
                ModelEntry("text-1", "llm", "http://llm.test/v1"),
                ModelEntry("vector-1", "embedding", None),
            ),
        )

    def test_rejects_malformed_json(self):
        with self.assertRaises(ValueError) as raised:
            load_models("[{")

        self.assertEqual(str(raised.exception), "invalid_model_registry")

    def test_rejects_a_document_that_is_not_a_list(self):
        with self.assertRaises(ValueError):
            load_models('{"id": "text-1", "capability": "llm"}')

    def test_rejects_an_entry_that_is_not_an_object(self):
        with self.assertRaises(ValueError):
            load_models('["text-1"]')

    def test_rejects_a_missing_or_blank_id(self):
        with self.assertRaises(ValueError):
            load_models('[{"capability": "llm"}]')
        with self.assertRaises(ValueError):
            load_models('[{"id": "", "capability": "llm"}]')

    def test_rejects_an_unknown_capability(self):
        with self.assertRaises(ValueError):
            load_models('[{"id": "text-1", "capability": "audio"}]')

    def test_rejects_a_non_string_base_url(self):
        with self.assertRaises(ValueError):
            load_models('[{"id": "text-1", "capability": "llm", "base_url": 7}]')

    def test_blank_base_url_becomes_none(self):
        entries = load_models('[{"id": "text-1", "capability": "llm", "base_url": ""}]')

        self.assertEqual(entries, (ModelEntry("text-1", "llm", None),))


class ModelRegistryTest(unittest.TestCase):
    def test_registers_and_resolves_capabilities(self):
        registry = ModelRegistry()
        registry.register("text-1", "llm", "http://llm.test/v1")

        self.assertEqual(registry.get("text-1"), "llm")
        self.assertEqual(registry.resolve("text-1"), ModelEntry("text-1", "llm", "http://llm.test/v1"))
        self.assertEqual(registry.all(), {"text-1": "llm"})

    def test_unknown_models_resolve_to_none(self):
        registry = ModelRegistry((ModelEntry("text-1", "llm"),))

        self.assertIsNone(registry.get("missing"))
        self.assertIsNone(registry.resolve("missing"))

    def test_registering_the_same_id_replaces_the_entry(self):
        registry = ModelRegistry((ModelEntry("shared", "llm"),))
        registry.register("shared", "embedding")

        self.assertEqual(registry.get("shared"), "embedding")
        self.assertEqual(registry.all(), {"shared": "embedding"})


class DefaultRegistryTest(unittest.TestCase):
    def test_builtin_entries_follow_the_configured_models_and_urls(self):
        registry = default_registry(
            Settings(
                inference_model="text-1",
                inference_base_url="http://inference.test/v1",
                image_model="image-1",
                image_base_url="http://image.test/v1",
                embedding_model="vector-1",
                embedding_base_url="http://embedding.test/v1",
                video_model="video-1",
            )
        )

        self.assertEqual(
            registry.all(),
            {"text-1": "llm", "image-1": "image", "vector-1": "embedding", "video-1": "video"},
        )
        self.assertEqual(registry.resolve("video-1"), ModelEntry("video-1", "video", "http://inference.test/v1"))

    def test_configured_model_json_overrides_the_builtin_entries(self):
        registry = default_registry(
            Settings(models='[{"id": "custom-llm", "capability": "llm", "base_url": "http://custom.test"}]')
        )

        self.assertEqual(registry.all(), {"custom-llm": "llm"})

    def test_blank_model_json_falls_back_to_the_builtin_entries(self):
        registry = default_registry(Settings(models="   "))

        self.assertEqual(
            set(registry.all()), {"gpt-4o-mini", "gpt-image-1", "text-embedding-3-small", "sora-2"}
        )


if __name__ == "__main__":
    unittest.main()
