"""Behavior checks for the environment-fed model capability registry."""

import unittest

from config.settings import Settings
from registry.models import ModelEntry, default_registry, load_models

CONFIGURED = {
    "inference_base_url": "https://llm.example/v1",
    "inference_model": "chat-model",
    "image_base_url": "https://image.example/v1",
    "image_model": "image-model",
    "embedding_base_url": "https://embedding.example/v1",
    "embedding_model": "embedding-model",
    "video_model": "video-model",
}


class ModelRegistryTest(unittest.TestCase):
    def test_default_registry_exposes_builtin_models_with_their_capabilities(self):
        registry = default_registry(Settings(**CONFIGURED))

        self.assertEqual(registry.get("chat-model"), "llm")
        self.assertEqual(registry.get("image-model"), "image")
        self.assertEqual(registry.get("embedding-model"), "embedding")
        self.assertEqual(registry.get("video-model"), "video")
        self.assertEqual(
            registry.resolve("video-model"), ModelEntry("video-model", "video", "https://llm.example/v1")
        )
        self.assertIsNone(registry.resolve("unknown-model"))
        self.assertIsNone(registry.get("unknown-model"))

    def test_default_registry_reads_the_models_environment_json(self):
        settings = Settings(models='[{"id": "m1", "capability": "image", "base_url": "https://m.example"}]')
        registry = default_registry(settings)

        self.assertEqual(registry.all(), {"m1": "image"})
        self.assertEqual(registry.resolve("m1"), ModelEntry("m1", "image", "https://m.example"))

    def test_load_models_rejects_invalid_json_and_unknown_capabilities(self):
        with self.assertRaises(ValueError) as invalid_json:
            load_models("{not json")
        self.assertEqual(str(invalid_json.exception), "invalid_model_registry")

        with self.assertRaises(ValueError) as invalid_capability:
            load_models('[{"id": "m1", "capability": "audio"}]')
        self.assertEqual(str(invalid_capability.exception), "invalid_model_registry")
